package com.hbm_m.explosion;

import com.hbm_m.platform.BlastGenerationHooks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.concurrent.CompletableFuture;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Ticket ownership stays on the server thread. Only requested() is read by generation workers. */
public final class BlastFeatureWindow {
    public static final java.util.concurrent.atomic.LongAdder parallelSurfaces = new java.util.concurrent.atomic.LongAdder();
    // Generation workers may only inspect the concurrent view of physical claims.
    private static final java.util.Map<ServerLevel, java.util.Set<Long>> SURFACES =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public static boolean requested(ServerLevel level, long pos) {
        var claims = SURFACES.get(level);
        if (claims == null || claims.isEmpty()) return false;
        // FEATURES requests CARVERS (and therefore SURFACE) one chunk past each claim.
        for (int i = 0; i < 9; i++) if (claims.contains(neighbor(pos, i))) return true;
        return false;
    }
    private static final java.util.Map<ServerLevel, Long2IntOpenHashMap> SHARED = new java.util.WeakHashMap<>();
    private static final TicketType<Long> TYPE = TicketType.create("hbm_m_blast_features", Long::compare);
    private final Long2IntOpenHashMap owners;
    private final LongLinkedOpenHashSet warmFeatures = new LongLinkedOpenHashSet();
    private final Runnable wake;
    private static final int MAX_CLAIMS = 2048;
    private static final int WARM_LIMIT = Math.max(0, Math.min(MAX_CLAIMS,
            Integer.getInteger("hbm.mk5WarmCap", CraterPressure.heapBudget(288, 384, 1280))));
    private static final int PRESSURE_LIMIT = Math.min(WARM_LIMIT, CraterPressure.heapBudget(160, 256, 768));
    private static final boolean SAMPLE = Boolean.getBoolean("hbm.mk5Slice");
    private final long[] stageNs = new long[4];
    private int sampled, requested;

    String diagnostics() {
        long[] ms = new long[4];
        for (int i = 0; i < ms.length; i++) ms[i] = stageNs[i] / Math.max(1, sampled) / 1_000_000;
        return "claims=" + claims.size() + " peakClaims=" + peakClaims + " warmFeatures=" + warmFeatures.size()
                + " parallelSurfacesJvm=" + parallelSurfaces.sum()
                + " cap=" + WARM_LIMIT + " evictions=" + evictions + " warmHits=" + warmHits
                + " coldSamples=" + sampled + (sampled == 0 ? " meanReadyMs=unavailable" : BlastGenerationHooks.stageTimes(ms));
    }
    private boolean scheduled;
    int peakClaims, warmHits, evictions;
    private final ServerLevel level;
    private final int target = BlastGenerationHooks.featureLevel();
    private final int distance = net.minecraft.server.level.ChunkLevel.byStatus(
            net.minecraft.server.level.FullChunkStatus.FULL) - target;
    private final Long2ObjectOpenHashMap<Claim> claims = new Long2ObjectOpenHashMap<>();
    final LongLinkedOpenHashSet reads = new LongLinkedOpenHashSet();
    final LongLinkedOpenHashSet writes = new LongLinkedOpenHashSet();

    private static final class Claim {
        int refs, retries;
        long start;
        long[] times;
        int stage;
        ChunkHolder holder;
        CompletableFuture<ChunkAccess> future;
    }

    BlastFeatureWindow(ServerLevel level, Runnable wake) {
        this.wake = wake;
        owners = SHARED.computeIfAbsent(level, ignored -> new Long2IntOpenHashMap());
        this.level = level;
    }

    private static long neighbor(long key, int index) {
        return ChunkPos.asLong(ChunkPos.getX(key) + index % 3 - 1, ChunkPos.getZ(key) + index / 3 - 1);
    }

    void keep(long key) {
        if (warmFeatures.addAndMoveToLast(key)) claims.get(key).refs++;
        int limit = CraterPressure.constrained() ? PRESSURE_LIMIT : WARM_LIMIT;
        // Avoid releasing hundreds of claims on the first pressured tick or overflowing pendingUnloads.
        for (int i = 0; i < 4 && warmFeatures.size() > limit && !BlastGenerationHooks.unloadBacklog(level); i++) evict();
    }

    private void evict() {
        drop(warmFeatures.removeFirstLong());
        evictions++;
    }

    void cool(long key) {
        if (warmFeatures.remove(key)) drop(key);
    }

    void coolAll() {
        while (!warmFeatures.isEmpty()) drop(warmFeatures.removeFirstLong());
    }

    void acquire(long key) {
        if (warmFeatures.contains(key)) warmHits++;
        for (int i = 0; i < 9; i++) {
            long k = neighbor(key, i);
            Claim claim = claims.get(k);
            if (claim == null) {
                // Even with no overlap the active windows use at most (128 + 64) * 9 slots.
                while (claims.size() >= MAX_CLAIMS) evict();
                claim = new Claim();
                if (owners.addTo(k, 1) == 0) {
                    //? if neoforge && <26.1 {
                    /*SURFACES.computeIfAbsent(level, ignored -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(k);
                    *///?}
                    level.getChunkSource().addRegionTicket(TYPE, new ChunkPos(k), distance, k);
                }
                claims.put(k, claim);
                peakClaims = Math.max(peakClaims, claims.size());
            } else if (warmFeatures.contains(k)) warmFeatures.addAndMoveToLast(k);
            claim.refs++;
        }
    }

    void flush() {
        if (!scheduled) return;
        scheduled = false;
        BlastGenerationHooks.flushGeneration(level);
    }

    ChunkAccess ready(long key) {
        var map = level.getChunkSource().chunkMap;
        ChunkAccess center = null;
        boolean complete = true;
        for (int i = 0; i < 9; i++) {
            long k = neighbor(key, i);
            Claim claim = claims.get(k);
            var holder = map.getVisibleChunkIfPresent(k);
            if (holder == null || holder.getTicketLevel() > target) {
                complete = false;
                continue;
            }
            if (claim.holder != holder || claim.future == null) {
                claim.holder = holder;
                if (SAMPLE && (requested++ & 15) == 0 && !BlastGenerationHooks.stageReady(holder, 0)) {
                    claim.start = System.nanoTime();
                    claim.stage = 0;
                    claim.times = new long[4];
                } else claim.times = null;
                claim.future = BlastGenerationHooks.features(level, holder);
                scheduled = true;
                if (!claim.future.isDone()) claim.future.whenComplete((chunk, error) -> wake.run());
            }
            if (SAMPLE && claim.times != null) {
                while (claim.stage < 4 && BlastGenerationHooks.stageReady(holder, claim.stage)) {
                    claim.times[claim.stage++] = System.nanoTime() - claim.start;
                }
                if (claim.stage == 4) {
                    for (int j = 0; j < 4; j++) stageNs[j] += claim.times[j];
                    sampled++;
                    claim.times = null;
                }
            }
            if (!claim.future.isDone()) {
                complete = false;
                continue;
            }
            if (claim.future.isCompletedExceptionally()) {
                if (claim.retries++ >= 3) claim.future.join();
                claim.future = null;
                complete = false;
                continue;
            }
            var chunk = claim.future.getNow(null);
            if (chunk == null || !BlastGenerationHooks.featuresComplete(holder, chunk)) {
                claim.future = null;
                complete = false;
            } else if (key == k) center = chunk;
        }
        return complete ? center : null;
    }

    private void unticket(long key) {
        if (owners.addTo(key, -1) != 1) return;
        owners.remove(key);
        //? if neoforge && <26.1 {
        /*SURFACES.get(level).remove(key);
        *///?}
        level.getChunkSource().removeRegionTicket(TYPE, new ChunkPos(key), distance, key);
    }

    private void drop(long key) {
        if (--claims.get(key).refs != 0) return;
        claims.remove(key);
        unticket(key);
    }

    void release(long key) {
        for (int i = 0; i < 9; i++) drop(neighbor(key, i));
    }

    void close() {
        for (long key : claims.keySet()) unticket(key);
        warmFeatures.clear();
        claims.clear();
        reads.clear();
        writes.clear();
    }
}

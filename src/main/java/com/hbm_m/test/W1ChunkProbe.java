package com.hbm_m.test;

import com.hbm_m.explosion.W1ProtoCarver;
import com.hbm_m.explosion.BlastChunkUtil;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.BlastGenerationHooks;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import com.hbm_m.platform.LevelHooks;
import java.util.BitSet;
import java.util.LinkedHashMap;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;

/** Isolated disk round trip in the disposable GameTest world. */
final class W1ChunkProbe {
    private static final TicketType<ChunkPos> PROBE = TicketType.create(
            "hbm_m_w1_probe", java.util.Comparator.comparingLong(ChunkPos::toLong));
    final GameTestHelper helper;
    private final ServerLevel level;
    private final int baseline;
    private final int features = BlastGenerationHooks.featureLevel();
    private final int distance = ChunkLevel.byStatus(FullChunkStatus.FULL) - features;
    private final Map<ChunkPos, Integer> refs = new LinkedHashMap<>();
    private final Map<ChunkPos, ChunkHolder> holders = new LinkedHashMap<>();
    private final Map<ChunkPos, CompletableFuture<ChunkAccess>> requests = new LinkedHashMap<>();
    private record Bowl(BitSet mask, Int2ObjectOpenHashMap<BlockState> replacements, int[] fluids) {}
    private final Map<ChunkPos, Bowl> bowls = new LinkedHashMap<>();
    private final ChunkPos[] centers;
    private final long start = System.nanoTime();
    private enum Phase { GENERATE, UNLOAD, FULL, RELOAD, SETTLE }
    private Phase phase = Phase.GENERATE;
    private int ticks, promoted, fullClaims;

    W1ChunkProbe(GameTestHelper helper, BlockPos anchor) {
        this.helper = helper;
        level = helper.getLevel();
        baseline = level.getChunkSource().getLoadedChunksCount();
        int x = (anchor.getX() >> 4) + 40;
        int z = (anchor.getZ() >> 4) - 30;
        centers = new ChunkPos[]{new ChunkPos(x, z), new ChunkPos(x + 1, z)};
    }

    private void neighborhood(ChunkPos center, int delta) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            ChunkPos pos = new ChunkPos(ChunkPos.getX(center.toLong()) + x, ChunkPos.getZ(center.toLong()) + z);
            int count = refs.merge(pos, delta, Integer::sum);
            if (count == 1 && delta == 1) level.getChunkSource().addRegionTicket(PROBE, pos, distance, pos);
            if (count == 0) {
                level.getChunkSource().removeRegionTicket(PROBE, pos, distance, pos);
                refs.remove(pos);
            }
        }
    }

    void release() {
        for (ChunkPos pos : refs.keySet()) level.getChunkSource().removeRegionTicket(PROBE, pos, distance, pos);
        refs.clear();
        while (fullClaims > 0) BlastChunkUtil.releaseChunkAsync(level, centers[--fullClaims].toLong());
        while (promoted > 0) {
            var pos = centers[--promoted];
            level.getChunkSource().removeRegionTicket(PROBE, pos, 1, pos);
        }
        requests.clear();
        holders.clear();

    }

    boolean tick() {
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        if (elapsedMs >= 90_000) throw new IllegalStateException("W1 timeout, phase=" + phase
                + " requests=" + requests.size() + " promoted=" + promoted + " ticks=" + ticks);
        if (++ticks == 1) {
            for (ChunkPos pos : centers) neighborhood(pos, 1);
            MainRegistry.LOGGER.info("[MK5-W1] seed={} level={} unique={} baseline={}",
                    level.getSeed(), features, refs.size(), baseline);
        } else if (phase == Phase.GENERATE) {
            if (!ready()) return false;
            for (var pos : centers) if (!W1ProtoCarver.exclusive(level, proto(pos))) return false;
            for (var pos : centers) carve(pos);
            for (var pos : centers) neighborhood(pos, -1);
            if (!refs.isEmpty()) throw new IllegalStateException("Unbalanced W1 tickets");
            release();
            phase = Phase.UNLOAD;
        } else if (phase == Phase.FULL) {
            for (var pos : centers) if (BlastChunkUtil.liveChunkNow(level, pos.toLong()) == null) return false;
            for (var pos : centers) {
                verify(BlastChunkUtil.liveChunkNow(level, pos.toLong()));
            }
            for (var pos : centers) {
                level.getChunkSource().addRegionTicket(PROBE, pos, 1, pos);
                promoted++;
            }
            phase = Phase.RELOAD;
        } else if (phase == Phase.RELOAD) {
            var map = level.getChunkSource().chunkMap;
            for (var pos : centers) {
                if (BlastGenerationHooks.ticking(map.getVisibleChunkIfPresent(pos.toLong())) == null) return false;
            }
            for (var pos : centers) verify(BlastGenerationHooks.ticking(map.getVisibleChunkIfPresent(pos.toLong())));
            release();
            phase = Phase.SETTLE;
        } else {
            int count = level.getChunkSource().getLoadedChunksCount();
            if (count > baseline + 64) return false;
            for (var pos : centers) if (!BlastGenerationHooks.unloaded(level, pos)) return false;
            if (phase == Phase.SETTLE) {
                MainRegistry.LOGGER.info("[MK5-W1] final={} baseline={} elapsedMs={}", count, baseline, elapsedMs);
                return true;
            }
            BlastGenerationHooks.verifyDisk(level, centers);
            MainRegistry.LOGGER.info("[MK5-W1] disk FEATURES verified for both centers, loaded={}", count);
            for (var pos : centers) {
                BlastChunkUtil.addBlastTicket(level, pos.toLong());
                fullClaims++;
            }
            phase = Phase.FULL;
        }
        return false;
    }

    private boolean ready() {
        boolean ready = true;
        for (ChunkPos pos : refs.keySet()) {
            var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos.toLong());
            if (holder == null || holder.getTicketLevel() > features) {
                ready = false;
                continue;
            }
            if (holder.getTicketLevel() != features || holders.computeIfAbsent(pos, p -> holder) != holder)
                throw new IllegalStateException("W1 holder promoted or replaced at " + pos + " level=" + holder.getTicketLevel());
            var future = requests.computeIfAbsent(pos, p -> BlastGenerationHooks.features(level, holder));
            if (!future.isDone()) ready = false;
            else {
                ChunkAccess chunk;
                try {
                    chunk = future.getNow(null);
                } catch (RuntimeException error) {
                    throw new IllegalStateException("W1 at " + pos + " level=" + holder.getTicketLevel() + ": " + error, error);
                }
                if (!(chunk instanceof ProtoChunk) || !BlastGenerationHooks.atFeatures(chunk))
                    throw new IllegalStateException("W1 requires fresh FEATURES terrain at " + pos + " level=" + holder.getTicketLevel() + ", got " + chunk);
            }
        }
        BlastGenerationHooks.flushGeneration(level);
        return ready;
    }

    private ProtoChunk proto(ChunkPos pos) {
        return (ProtoChunk) requests.get(pos).getNow(null);
    }

    private void carve(ChunkPos pos) {
        var chunk = proto(pos);
        int min = LevelHooks.minY(level);
        int top = chunk.getSections().length * 16;
        int bottom = Math.max(min + 8, chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, 8, 8) - 10);
        var mask = new BitSet();
        var floor = new Int2ObjectOpenHashMap<BlockState>();
        // Keep ocean water outside the open test bowl so a normal fluid tick
        // cannot be mistaken for a failed disk round trip.
        int rim = Math.min(top - 1, Math.max(bottom + 8, level.getSeaLevel() + 2) - min);
        for (int x = 1; x <= 15; x++) for (int z = 1; z <= 15; z++) {
            int r2 = (x - 8) * (x - 8) + (z - 8) * (z - 8);
            if (r2 > 36) {
                if (r2 <= 49) for (int y = bottom - min; y <= rim; y++) {
                    int bit = W1ProtoCarver.index(x, y, z);
                    mask.set(bit);
                    floor.put(bit, Blocks.GLASS.defaultBlockState());
                }
                continue;
            }
            int y = bottom - min + 6 - (int) Math.sqrt(36 - r2);
            floor.put(W1ProtoCarver.index(x, y, z), Blocks.GOLD_BLOCK.defaultBlockState());
            for (; y < top; y++) mask.set(W1ProtoCarver.index(x, y, z));
        }
        var marker = new BlockPos(pos.getMinBlockX() + 8, bottom + 1, pos.getMinBlockZ() + 8);
        BlastGenerationHooks.seedPending(chunk, marker);
        if (!W1ProtoCarver.carve(level, chunk, mask, floor)) throw new IllegalStateException("Lost ownership " + pos);
        bowls.put(pos, new Bowl(mask, floor, new int[chunk.getSections().length]));
        verifyMetadata(chunk, mask);
        MainRegistry.LOGGER.info("[MK5-W1] carved {} bottom={} mask={} floor={}", pos, bottom, mask.cardinality(), floor.size());
    }

    private void verifyMetadata(ChunkAccess chunk, BitSet mask) {
        int min = LevelHooks.minY(level);
        for (var pos : chunk.getBlockEntitiesPos()) {
            if (mask.get(W1ProtoCarver.index(pos.getX(), pos.getY() - min, pos.getZ())))
                throw new IllegalStateException("Residual block entity " + pos);
        }
        var lists = chunk.getPostProcessing();
        for (int s = 0; s < lists.length; s++) {
            if (lists[s] != null) for (short packed : lists[s]) {
                int bit = W1ProtoCarver.index(packed, (s << 4) + ((packed >>> 4) & 15), packed >>> 8);
                if (mask.get(bit)) throw new IllegalStateException("Residual postprocessing " + bit);
            }
            int bit = mask.nextSetBit(s << 12);
            if (bit >= 0 && bit < (s + 1) * 4096) {
                int[] fluids = bowls.get(chunk.getPos()).fluids();
                fluids[s] = BlastGenerationHooks.checkCounts(chunk.getSections()[s], phase == Phase.RELOAD ? fluids[s] : -1);
            }
        }
    }

    private void verify(LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        Bowl bowl = bowls.get(pos);
        var mask = bowl.mask();
        verifyMetadata(chunk, mask);
        var at = new BlockPos.MutableBlockPos();
        int columns = 0;
        int min = LevelHooks.minY(level);
        for (int bit = mask.nextSetBit(0); bit >= 0; bit = mask.nextSetBit(bit + 1)) {
            int x = bit & 15, z = (bit >>> 4) & 15, y = min + (bit >>> 8);
            at.set(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z);
            var expected = bowl.replacements().getOrDefault(bit, Blocks.AIR.defaultBlockState());
            if (chunk.getBlockState(at) != expected)
                throw new IllegalStateException("Disk mismatch " + at + " expected=" + expected + " actual=" + chunk.getBlockState(at));
            if (!expected.is(Blocks.GOLD_BLOCK)) continue;
            columns++;
            for (var type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE,
                    Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.OCEAN_FLOOR}) {
                int height = chunk.getHeight(type, x, z);
                if (height != y) throw new IllegalStateException(type + " at " + at + " got " + height);
            }
            at.move(0, 1, 0);
            int sky = level.getBrightness(LightLayer.SKY, at);
            if (sky != 15) throw new IllegalStateException("Sky at " + at + " got " + sky);
        }
        MainRegistry.LOGGER.info("[MK5-W1] {} {} verified={} columns={} sky=15",
                phase == Phase.FULL ? "FULL" : "BLOCK_TICKING", pos, mask.cardinality(), columns);
    }
}

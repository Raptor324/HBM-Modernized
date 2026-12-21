package com.hbm_m.explosion;

import com.hbm_m.main.MainRegistry;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Server-thread batches. Detach both paths before ticket release. DH bakes its own lighting. */
public final class CraterLodUpdates {
    private static final int SNAPSHOT_CAP = CraterPressure.heapBudget(48, 128, 256);
    private static final LinkedHashMap<Tile, LinkedHashMap<Key, Work>> tiles = new LinkedHashMap<>();
    private record Tile(ServerLevel level, int x, int z) {}
    private static final long RETRY_NS = 250_000_000L;
    private static final long TIMEOUT_NS = 60_000_000_000L;
    private record Work(ChunkAccess terrain, boolean features, long queued, long retryAt) {}
    private static int snapshots, peak, merged, batches, peakDh, throttled, sentW1, lostW1, busyRetries;
    private record Key(ServerLevel level, long pos) {}
    private static Bridge bridge;
    private static boolean initialized;
    private static int sent, expired;

    private CraterLodUpdates() {}

    private static boolean enabled() {
        if (!initialized) {
            initialized = true;
            try {
                if (!"false".equalsIgnoreCase(System.getProperty("hbm.mk5DhUpdates"))) {
                    bridge = Bridge.resolve();
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
                disable(error);
            }
        }
        return bridge != null;
    }

    private static Tile tile(Key key) {
        return new Tile(key.level, net.minecraft.world.level.ChunkPos.getX(key.pos) >> 2,
                net.minecraft.world.level.ChunkPos.getZ(key.pos) >> 2);
    }

    public static void schedule(ServerLevel level, ChunkAccess chunk) {
        boolean features = chunk instanceof net.minecraft.world.level.chunk.ProtoChunk;
        if (!enabled() || BlastChunkUtil.serverShuttingDown(level)) return;
        BombLifecycleHooks.ensureRegistered();
        var key = new Key(level, chunk.getPos().toLong());
        try {
            var tile = tile(key);
            if (snapshots >= SNAPSHOT_CAP && !(tiles.containsKey(tile) && tiles.get(tile).containsKey(key))) {
                if (features) lostW1++;
                else expired++;
                if (lostW1 + expired == 1) MainRegistry.LOGGER.warn("[MK5-DH] snapshot limit reached");
                return;
            }
            var copy = com.hbm_m.platform.BlastGenerationHooks.lodSnapshot(level, chunk);
            var group = tiles.computeIfAbsent(tile, ignored -> new LinkedHashMap<>());
            long now = System.nanoTime();
            if (group.put(key, new Work(copy, features, now, now)) == null) snapshots++;
            else merged++;
            peak = Math.max(peak, snapshots);
        } catch (RuntimeException | LinkageError error) {
            disable(error);
        }
    }

    /** Lower admission under pressure, retaining room for up to 64 W0 edits already in flight. */
    public static boolean backlogged() {
        return bridge != null && snapshots >= (CraterPressure.constrained() ? SNAPSHOT_CAP / 3 : SNAPSHOT_CAP - 64);
    }

    static void tick() {
        if (bridge == null || tiles.isEmpty()) return;
        int budget;
        try {
            int depth = (int) bridge.depth.invoke(bridge.manager);
            peakDh = Math.max(peakDh, depth);
            budget = depth < 64 ? 12 : depth < 192 ? 8 : depth < 384 ? 6 : depth < 768 ? 4 : 2;
            if (budget < 12) throttled++;
            batches++;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            disable(error);
            return;
        }
        long end = System.nanoTime() + 1_000_000L;
        int groups = tiles.size();
        while (groups-- > 0 && budget > 0 && System.nanoTime() < end) {
            var first = tiles.entrySet().iterator().next();
            Tile tile = first.getKey();
            var group = tiles.remove(tile);
            int count = group.size();
            while (count-- > 0 && budget > 0 && System.nanoTime() < end) {
                var key = group.keySet().iterator().next();
                Work work = group.remove(key);
                long now = System.nanoTime();
                if (now - work.retryAt < 0) {
                    group.put(key, work);
                    continue;
                }
                budget--;
                snapshots--;
                if (BlastChunkUtil.serverShuttingDown(key.level)) continue;
                try {
                    if (bridge.submit(key.level, work.terrain)) {
                        if (work.features) sentW1++;
                        else sent++;
                    } else if (now - work.queued < TIMEOUT_NS) {
                        // DH debounces for 250 ms and can keep a distant position busy for seconds.
                        // Waiting must not consume the next tick's dispatch slots.
                        busyRetries++;
                        group.put(key, new Work(work.terrain, work.features, work.queued, now + RETRY_NS));
                        snapshots++;
                    } else if (work.features) lostW1++;
                    else expired++;
                } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
                    disable(error);
                    return;
                }
            }
            if (!group.isEmpty()) tiles.put(tile, group);
        }
    }

    private static void disable(Throwable error) {
        bridge = null;
        tiles.clear();
        snapshots = 0;
        MainRegistry.LOGGER.warn("[MK5-DH] optional updates disabled", error);
    }

    static void clear() {
        if (bridge != null) MainRegistry.LOGGER.info("[MK5-DH] w0Submitted={} lostW0={} busyRetries={}",
                sent, expired, busyRetries);
        if (bridge != null) MainRegistry.LOGGER.info("[MK5-DH] w1Submitted={} lostW1={} pending={} peakSnapshots={} merged={} batches={} peakDh={} throttled={}",
                sentW1, lostW1, snapshots, peak, merged, batches, peakDh, throttled);
        tiles.clear();
        snapshots = peak = merged = batches = peakDh = throttled = sentW1 = lostW1 = 0;
        sent = expired = busyRetries = 0;
    }

    // DH 3.4.1 core 5767db34. Mirror the server-side save hook, retaining DH's filters.
    private record Bridge(Method wrapLevel, Constructor<?> wrapChunk, Method busy, Object api, Method submit,
                          Object manager, Method depth) {
        static Bridge resolve() throws ReflectiveOperationException {
            //? if forge {
            var mods = net.minecraftforge.fml.ModList.get();
            String suffix = "_forge";
            //?} else {
            /*var mods = net.neoforged.fml.ModList.get();
            String suffix = "_neoforge";
            *///?}
            var mod = mods.getModContainerById("distanthorizons");
            if (mod.isEmpty() || !"3.4.1".equals(mod.get().getModInfo().getVersion().toString())) return null;
            String root = "com.seibel.distanthorizons.";
            Class<?> level = Class.forName(root + "core.wrapperInterfaces.world.ILevelWrapper");
            Class<?> chunk = Class.forName(root + "core.wrapperInterfaces.chunk.IChunkWrapper");
            Class<?> server = Class.forName(root + "core.api.internal.ServerApi");
            Class<?> queues = Class.forName(root + "core.api.internal.chunkUpdating.WorldChunkUpdateManager");
            // Forgix multi-loader jars keep the intermediary wrapper under the bare name.
            String wrappers = root + "common.wrappers.";
            if (CraterLodUpdates.class.getClassLoader().getResource(
                    (wrappers + "world.ServerLevelWrapper" + suffix).replace('.', '/') + ".class") == null)
                suffix = "";
            return new Bridge(
                    Class.forName(wrappers + "world.ServerLevelWrapper" + suffix).getMethod("getWrapper", ServerLevel.class),
                    Class.forName(wrappers + "chunk.ChunkWrapper" + suffix).getConstructor(ChunkAccess.class, level),
                    Class.forName(root + "core.api.internal.SharedApi").getMethod("isChunkAtChunkPosAlreadyUpdating", level, int.class, int.class),
                    server.getField("INSTANCE").get(null), server.getMethod("serverChunkSaveEvent", chunk, level),
                    queues.getField("INSTANCE").get(null), queues.getMethod("getTotalQueuedCount"));
        }

        boolean submit(ServerLevel level, ChunkAccess chunk) throws ReflectiveOperationException {
            Object wrapped = wrapLevel.invoke(null, level);
            long key = chunk.getPos().toLong();
            if (wrapped == null || (boolean) busy.invoke(null, wrapped,
                    net.minecraft.world.level.ChunkPos.getX(key), net.minecraft.world.level.ChunkPos.getZ(key))) return false;
            submit.invoke(api, wrapChunk.newInstance(chunk, wrapped), wrapped);
            return true;
        }
    }
}

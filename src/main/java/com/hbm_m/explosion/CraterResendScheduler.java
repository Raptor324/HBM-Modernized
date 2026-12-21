package com.hbm_m.explosion;

import java.util.LinkedHashSet;
import java.util.concurrent.CompletableFuture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Deduplicate completed light work and budget actual sends, even if futures complete together. */
public final class CraterResendScheduler {
    private record Pending(ServerLevel level, long chunkPos) {}

    private static final LinkedHashSet<Pending> READY = new LinkedHashSet<>();
    private static final int PER_TICK = 4;

    private CraterResendScheduler() {}

    static void schedule(ServerLevel level, LevelChunk chunk, CompletableFuture<?> lighting) {
        CraterLodUpdates.schedule(level, chunk);
        if (level.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false).isEmpty()) return;
        BombLifecycleHooks.ensureRegistered();
        Pending pending = new Pending(level, chunk.getPos().toLong());
        lighting.thenRunAsync(() -> {
            if (!BlastChunkUtil.serverShuttingDown(level)) READY.add(pending);
        }, level.getServer());
    }

    public static void clear() {
        CraterLodUpdates.clear();
        READY.clear();
    }

    static void serverTick() {
        CraterLodUpdates.tick();
        long deadline = System.nanoTime() + 1_000_000L;
        for (int i = 0; i < PER_TICK && !READY.isEmpty() && System.nanoTime() < deadline; i++) {
            var it = READY.iterator();
            Pending pending = it.next();
            it.remove();
            if (!BlastChunkUtil.serverShuttingDown(pending.level())) {
                BlastChunkUtil.sendWholesaleResend(pending.level(), pending.chunkPos());
            }
        }
    }
}

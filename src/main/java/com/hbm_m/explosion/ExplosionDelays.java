package com.hbm_m.explosion;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** TickTask is an executor fairness hint, not a deadline. Drain due effects at SERVER_POST. */
public final class ExplosionDelays {
    private static final Map<MinecraftServer, ExplosionDelays> SERVERS = new ConcurrentHashMap<>();
    private final TreeMap<Long, ArrayDeque<Runnable>> due = new TreeMap<>();
    private long clock;
    private int previous;

    private ExplosionDelays(int tick) {
        previous = tick;
    }

    private long now(int tick) {
        clock += Integer.toUnsignedLong(tick - previous);
        previous = tick;
        return clock;
    }

    public static void after(ServerLevel level, int ticks, Runnable action) {
        MinecraftServer server = level.getServer();
        if (!server.isSameThread()) {
            server.execute(() -> after(level, ticks, action));
            return;
        }
        if (!server.isRunning()) return;
        int tick = server.getTickCount();
        var queue = SERVERS.computeIfAbsent(server, ignored -> new ExplosionDelays(tick));
        long deadline = queue.now(tick) + Math.max(1, ticks);
        queue.due.computeIfAbsent(deadline, ignored -> new ArrayDeque<>()).addLast(() -> {
            if (server.getLevel(level.dimension()) == level) action.run();
        });
    }

    public static void tick(MinecraftServer server) {
        if (server == null) return;
        var queue = SERVERS.get(server);
        if (queue == null) return;
        long now = queue.now(server.getTickCount());
        while (!queue.due.isEmpty() && queue.due.firstKey() <= now) {
            var batch = queue.due.pollFirstEntry().getValue();
            for (Runnable action : batch) {
                try {
                    action.run();
                } catch (RuntimeException error) {
                    com.hbm_m.main.MainRegistry.LOGGER.error("Delayed explosion task failed", error);
                }
            }
        }
        if (queue.due.isEmpty()) SERVERS.remove(server);
    }

    public static void clear(MinecraftServer server) {
        SERVERS.remove(server);
    }
}

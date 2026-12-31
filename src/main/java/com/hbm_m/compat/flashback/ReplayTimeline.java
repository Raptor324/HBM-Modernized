package com.hbm_m.compat.flashback;

import net.minecraft.world.phys.Vec3;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** One instance per snapshot. Flashback reads many recorded ticks before the next client tick. */
public final class ReplayTimeline {
    public interface Source {
        ReplayTimeline hbm_m$timeline();
        int getReplayTick();
    }

    private static final byte[] AUX = "hbm_m:aux_particle".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] TRACK = "hbm_m:missile_track".getBytes(StandardCharsets.US_ASCII);
    // Preserve packet order even for explosions at the same position or concurrent launches.
    private final Map<Object, ArrayDeque<Integer>> ticks = new HashMap<>();
    private int pending;

    private static boolean matches(byte[] bytes, byte[] channel, int tail) {
        return bytes.length >= 1 + channel.length + tail && bytes[0] == channel.length
                && Arrays.equals(bytes, 1, 1 + channel.length, channel, 0, channel.length);
    }

    public void recordPayload(byte[] bytes, int tick) {
        // Raw custom payload starts with a length-prefixed channel name. AuxParticlePacket
        // ends in three doubles regardless of the loader envelope around its NBT.
        if (matches(bytes, AUX, 24)) {
            ByteBuffer pos = ByteBuffer.wrap(bytes, bytes.length - 24, 24);
            record(new Vec3(pos.getDouble(), pos.getDouble(), pos.getDouble()), tick);
        } else if (matches(bytes, TRACK, 8)) {
            // S2CMissileTrackPacket ends in the recorded world's game time.
            record(ByteBuffer.wrap(bytes).getLong(bytes.length - 8), tick);
        }
    }

    private synchronized void record(Object key, int tick) {
        if (pending >= 16384) return;
        ticks.computeIfAbsent(key, ignored -> new ArrayDeque<>()).addLast(tick);
        pending++;
    }

    private synchronized int consume(Object key) {
        var queue = ticks.get(key);
        if (queue == null) return -1;
        int tick = queue.removeFirst();
        if (queue.isEmpty()) ticks.remove(key);
        pending--;
        return tick;
    }

    public int consumeTick(double x, double y, double z) {
        return consume(new Vec3(x, y, z));
    }

    public int consumeMissileTick(long worldTick) {
        return consume(worldTick);
    }
}

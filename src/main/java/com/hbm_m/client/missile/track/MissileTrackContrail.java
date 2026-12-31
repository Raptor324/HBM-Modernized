package com.hbm_m.client.missile.track;

import com.hbm_m.client.render.missile.MissileRenderData;
import com.hbm_m.client.render.missile.MissileRenderHelper;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.particle.nt.MissileContrailNT;
import com.hbm_m.particle.nt.ParticleEngineNT;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Contrail segments for network-tracked missiles.
 * Сегменты спавнятся в NT-движок (ParticleEngineNT) — рендер идёт в нашем
 * пайплайне AFTER_WEATHER и не клипается far plane'ом при активном DH.
 */
public final class MissileTrackContrail {

    private MissileTrackContrail() {}

    public static double spawnLive(ClientLevel level, MissileBaseEntity entity, float scale, double remainder) {
        // Flashback emission is owned by recorded samples, even if it happens to tick the entity too.
        if (MissileTrackClient.isEnabled() && com.hbm_m.client.ClientWorldFreeze.isFlashbackReplay()) return 0;
        return spawn(level, MissileVisualPose.live(entity, 0), MissileVisualPose.live(entity, 1),
                MissileRenderHelper.resolveFlightData(entity), scale, remainder, -1);
    }

    /** Sample the swept nozzle segment. Carry sub-block spacing across ticks, even on a slow launch. */
    static double spawn(ClientLevel level, MissileVisualPose from, MissileVisualPose to,
                        MissileRenderData data, float scale, double remainder, int replayTick) {
        if (MissileContrailNT.sprites == null) return 0;
        Vec3 anchor = new Vec3(to.x(), to.y(), to.z());
        double length = anchor.distanceTo(new Vec3(from.x(), from.y(), from.z()));
        if (length < 1.0E-6) return remainder;
        double spacing = halveContrail() ? 2.0 : 1.0;
        int limit = spacing > 1 ? 5 : 10;
        // A sparse or very fast update must still cover the entire segment, not just its first ten blocks.
        double step = Math.max(spacing, length / limit);
        double start = length > limit * spacing ? 0.5 * step : remainder % step;
        MissileVisualPose.Engines engines = MissileVisualPose.Engines.of(data);
        float size = data == null ? 1 : data.scale();
        Vec3 exhaust = to.point(0, -1, 0).subtract(anchor);
        double next = start;
        for (int i = 0; i < engines.count(); i++) {
            float x = engines.x(i) * size, y = engines.y * size, z = engines.z(i) * size;
            Vec3 a = from.point(x, y, z);
            Vec3 b = to.point(x, y, z);
            next = start;
            for (int n = 0; n < limit && next < length; n++, next += step) {
                Vec3 point = a.lerp(b, next / length);
                var trail = new MissileContrailNT(level, point.x, point.y, point.z,
                        exhaust.x, exhaust.y, exhaust.z, scale);
                trail.setReplayStart(replayTick);
                ParticleEngineNT.INSTANCE.add(trail);
            }
        }
        return length > limit * spacing ? 0 : Math.max(0, next - length);
    }

    public static boolean allowVapor() {
        return particleStatus() != net.minecraft.client.ParticleStatus.MINIMAL;
    }

    public static boolean isVaporHalved() {
        return particleStatus() == net.minecraft.client.ParticleStatus.DECREASED;
    }

    /** Горячий contrail на «минимум» и «меньше» — вдвое реже. */
    private static boolean halveContrail() {
        return particleStatus() != net.minecraft.client.ParticleStatus.ALL;
    }

    private static net.minecraft.client.ParticleStatus particleStatus() {
        return net.minecraft.client.Minecraft.getInstance().options.particles().get();
    }
}

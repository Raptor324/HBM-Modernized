package com.hbm_m.client.missile.track;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.client.render.far.LongRangeContext;
import com.hbm_m.client.render.missile.MissileRenderData;
import com.hbm_m.client.render.missile.MissileRenderHelper;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.particle.nt.MissileNozzleFlareNT;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** One snapshot per frame for the NT pass and the screen-space light pass. No particle integration. */
public final class MissileNozzleFlare {
    private static final List<Engine> ENGINES = new ArrayList<>();
    private static long collectedFrame = Long.MIN_VALUE;

    private MissileNozzleFlare() {}

    public record Engine(int id, MissileVisualPose pose, MissileVisualPose.Engines layout,
                         float modelScale, float scale, float phase) {
        public Vec3 lightCenter() {
            // One aggregate light for the symmetric cluster, inside the bright section of the jets.
            return pose.point(0, layout.y * modelScale - 0.8F * scale, 0);
        }

        boolean inBucket(LongRangeContext ctx, boolean far) {
            if (!ctx.isFiltered()) return true;
            var camera = ctx.camera();
            Vec3 cam = camera.getPosition();
            return (cam.distanceToSqr(pose.x(), pose.y(), pose.z()) > ctx.splitSq()) == far;
        }
    }

    static void invalidate() {
        collectedFrame = Long.MIN_VALUE;
        ENGINES.clear();
    }

    public static List<Engine> engines(float pt) {
        long frame = com.hbm_m.client.render.IrisShadowBatchCollector.renderFrame();
        if (collectedFrame == frame) return ENGINES;
        ENGINES.clear();
        var level = Minecraft.getInstance().level;
        if (level == null) return ENGINES;
        collectedFrame = frame;
        float time = (level.getGameTime() % 100000L) + pt;
        if (MissileTrackClient.isEnabled()) {
            for (var entry : MissileTrackClient.entries()) {
                if (!MissileTrackClient.shouldUseTrackWorldRender(entry.entityId)) continue;
                var pose = entry.interpolate(pt);
                if (pose == null) continue;
                var data = MissileRenderHelper.resolveFromTrack(pose.current());
                if (data != null) add(entry.entityId, MissileVisualPose.tracked(pose), data,
                        pose.current().contrailScale(), time);
            }
        }
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof MissileBaseEntity missile) || !missile.isAlive()
                    || !missile.isEngineActive() || MissileTrackClient.shouldUseTrackWorldRender(missile.getId())) continue;
            add(missile.getId(), MissileVisualPose.live(missile, pt), MissileRenderHelper.resolveFlightData(missile),
                    missile.getContrailScaleForSync(), time);
        }
        return ENGINES;
    }

    private static void add(int id, MissileVisualPose pose, MissileRenderData data, float scale, float time) {
        ENGINES.add(new Engine(id, pose, MissileVisualPose.Engines.of(data),
                data == null ? 1 : data.scale(), scale, time * 1.37F + (id & 255)));
    }

    public static boolean hasAny() { return !ENGINES.isEmpty(); }

    public static boolean inBucket(LongRangeContext ctx, boolean far) {
        for (Engine engine : ENGINES) if (engine.inBucket(ctx, far)) return true;
        return false;
    }

    public static void render(LongRangeContext ctx, boolean far) {
        for (Engine engine : ENGINES) {
            if (engine.inBucket(ctx, far)) MissileNozzleFlareNT.render(ctx, engine);
        }
    }
}

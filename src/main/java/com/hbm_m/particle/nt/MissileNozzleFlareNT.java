package com.hbm_m.particle.nt;

import com.hbm_m.client.ClientRenderHandler.CustomRenderTypes;
import com.hbm_m.client.missile.track.MissileNozzleFlare.Engine;
import com.hbm_m.client.missile.track.MissileTrackWorldRender;
import com.hbm_m.client.render.ImmediateVertexWriter;
import com.hbm_m.client.render.far.LongRangeContext;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Render attached jets in the NT depth bucket of the hull. Only detached smoke has a particle lifetime. */
public final class MissileNozzleFlareNT {
    private static volatile SpriteSet sprites;

    private MissileNozzleFlareNT() {}

    public static void setSprites(SpriteSet set) { sprites = set; }

    public static void render(LongRangeContext ctx, Engine engine) {
        var set = sprites;
        if (set == null) return;
        var camera = ctx.camera();
        var pose = engine.pose();
        var rel = MissileTrackWorldRender.virtualizeWorld(pose.x(), pose.y(), pose.z(), camera.getPosition());
        var layout = engine.layout();
        var consumer = ctx.particleBuffers().getBuffer(CustomRenderTypes.nukeGlowAdd());
        var flash = set.get(0, 2);
        var glow = set.get(1, 2);
        float u = (flash.getU0() + flash.getU1()) * 0.5F;
        float v = (flash.getV0() + flash.getV1()) * 0.5F;
        var model = new Matrix4f().translation((float) rel.relX(), (float) rel.relY(), (float) rel.relZ())
                .scale(rel.screenScale()).rotate(pose.rotation());
        float radius = layout.radius * engine.modelScale();
        float length = engine.scale() * (3.4F + 0.24F * Mth.sin(engine.phase()));
        boolean distant = camera.getPosition().distanceToSqr(pose.x(), pose.y(), pose.z()) > 128 * 128;
        var right = new Vector3f(1, 0, 0).rotate(camera.rotation()).mul(radius * 1.9F * rel.screenScale());
        var up = new Vector3f(0, 1, 0).rotate(camera.rotation()).mul(radius * 1.9F * rel.screenScale());
        var center = new Vector3f();
        for (int i = 0; i < layout.count(); i++) {
            float x = layout.x(i) * engine.modelScale(), z = layout.z(i) * engine.modelScale();
            float y = layout.y * engine.modelScale() - 0.015F;
            float phase = engine.phase() + i * 2.1F;
            // Rings with shared endpoints. The root stays on the rim while the tip ripples.
            int sides = distant ? 4 : 8;
            for (int k = 0; k < sides; k++) {
                float a = k * (Mth.TWO_PI / sides), b = (k + 1) * (Mth.TWO_PI / sides);
                for (int band = 0; band < 3; band++) {
                    vertex(consumer, model, x, y, z, radius, length, phase, a, band, u, v);
                    vertex(consumer, model, x, y, z, radius, length, phase, b, band, u, v);
                    vertex(consumer, model, x, y, z, radius, length, phase, b, band + 1, u, v);
                    vertex(consumer, model, x, y, z, radius, length, phase, a, band + 1, u, v);
                }
                // Hot disk closes the open end for views straight up the exhaust.
                vertex(consumer, model, x, y, z, radius, length, phase, a, 0, u, v);
                vertex(consumer, model, x, y, z, radius, length, phase, b, 0, u, v);
                for (int n = 0; n < 2; n++)
                    ImmediateVertexWriter.texColor(consumer, model, x, y, z, 1, 0.98F, 0.77F, 1, u, v);
            }
            model.transformPosition(x, y - 0.8F * engine.scale(), z, center);
            ImmediateVertexWriter.billboardQuad(consumer, null, center.x, center.y, center.z, right, up,
                    1, 0.53F, 0.11F, 0.36F + 0.04F * Mth.sin(phase),
                    glow.getU0(), glow.getV0(), glow.getU1(), glow.getV1());
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, float x, float y, float z, float radius,
                               float length, float phase, float angle, int band, float u, float v) {
        float t = switch (band) { case 0 -> 0; case 1 -> 0.17F; case 2 -> 0.5F; default -> 1; };
        float wave = Mth.sin(phase + 3 * angle - 7 * t);
        float width = radius * (1 - t) * (0.87F + t * (1.3F + 0.42F * wave));
        float distance = length * t * (1 + 0.14F * t * wave);
        float heat = (1 - t) * (1 - t);
        ImmediateVertexWriter.texColor(out, matrix, x + width * Mth.cos(angle), y - distance,
                z + width * Mth.sin(angle), 1, 0.22F + heat * 0.69F, 0.035F + heat * 0.52F,
                0.68F * heat, u, v);
    }
}

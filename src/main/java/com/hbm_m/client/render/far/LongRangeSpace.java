package com.hbm_m.client.render.far;

import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * Shared coordinate space, near/far bucketing, and non-DH virtualization helpers
 * for all long-range renderers (both 3D meshes and {@code ParticleNT} effects).
 *
 * <p>When Distant Horizons is active, {@link LongRangePipeline} renders with an
 * extended projection ({@code far = 8e6}) and DH LOD depth copy, so objects use
 * true world offsets ({@code scale = 1.0}). When DH is inactive, distant objects
 * are pulled inside {@link #maxSafeRenderDistanceBlocks()} and scaled by
 * {@code max / dist} to preserve apparent angular size without far-plane clipping.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LongRangeSpace {

    private static final double FRUSTUM_SAFETY = 0.72D;
    private static final double MIN_VIRTUAL_DISTANCE_BLOCKS = 96.0D;
    private static final float EXTENDED_NEAR = 0.05F;
    private static final float EXTENDED_FAR = 8_000_000F;

    private static int cachedRenderDistance = -1;
    private static double cachedMaxSafeDistance = MIN_VIRTUAL_DISTANCE_BLOCKS;

    private LongRangeSpace() {}

    public static float extendedNear() { return EXTENDED_NEAR; }
    public static float extendedFar() { return EXTENDED_FAR; }

    /** Keep the frame's X, Y and W exactly, including view bob, zoom and roll. */
    public static Matrix4f extendedProjection(Matrix4fc frame) {
        float a = (EXTENDED_FAR + EXTENDED_NEAR) / (EXTENDED_FAR - EXTENDED_NEAR);
        float b = -2.0F * EXTENDED_NEAR * EXTENDED_FAR / (EXTENDED_FAR - EXTENDED_NEAR);
        return new Matrix4f(frame).m02(a * frame.m03()).m12(a * frame.m13())
                .m22(a * frame.m23()).m32(a * frame.m33() + b);
    }

    /** Maximum safe render distance (blocks) inside the vanilla projection frustum. */
    public static double maxSafeRenderDistanceBlocks() {
        Minecraft mc = Minecraft.getInstance();
        int chunks = mc.options.getEffectiveRenderDistance();
        if (chunks != cachedRenderDistance) {
            cachedRenderDistance = chunks;
            cachedMaxSafeDistance = Math.max(MIN_VIRTUAL_DISTANCE_BLOCKS, chunks * 16.0D * FRUSTUM_SAFETY);
        }
        return cachedMaxSafeDistance;
    }

    /**
     * Near/far content split distance in blocks (not squared), matching the vanilla
     * chunk geometry boundary ({@code (renderDistance + 1) * 16}).
     */
    public static float vanillaFarPlane() {
        try {
            Minecraft mc = Minecraft.getInstance();
            int rd = mc.options.getEffectiveRenderDistance();
            if (rd > 0) return (rd + 1) * 16.0F;
        } catch (Throwable ignored) {}
        return 1280.0F;
    }

    /** Camera-relative offset with fallback virtualization when DH is inactive. */
    public static Vec3 virtualizedOffset(double wx, double wy, double wz, Camera camera) {
        Vec3 camPos = camera.getPosition();
        double rx = wx - camPos.x;
        double ry = wy - camPos.y;
        double rz = wz - camPos.z;
        if (!FarTerrainBackends.isAnyActive()) {
            double max = maxSafeRenderDistanceBlocks();
            double dSq = rx * rx + ry * ry + rz * rz;
            if (dSq > max * max && dSq > 1.0E-8D) {
                double s = max / Math.sqrt(dSq);
                return new Vec3(rx * s, ry * s, rz * s);
            }
        }
        return new Vec3(rx, ry, rz);
    }

    /** Virtualization shrink factor ({@code 1.0F} when DH is active or object is within safe range). */
    public static float virtualScale(double wx, double wy, double wz, Camera camera) {
        if (FarTerrainBackends.isAnyActive()) {
            return 1.0F;
        }
        Vec3 camPos = camera.getPosition();
        double rx = wx - camPos.x;
        double ry = wy - camPos.y;
        double rz = wz - camPos.z;
        double dSq = rx * rx + ry * ry + rz * rz;
        double max = maxSafeRenderDistanceBlocks();
        if (dSq > max * max && dSq > 1.0E-8D) {
            return (float) (max / Math.sqrt(dSq));
        }
        return 1.0F;
    }

    /** Full camera-relative virtualized pose for 3D mesh renderers. */
    public static CameraRelativePose virtualizeWorld(double worldX, double worldY, double worldZ, Vec3 camera) {
        double relX = worldX - camera.x;
        double relY = worldY - camera.y;
        double relZ = worldZ - camera.z;
        if (FarTerrainBackends.isAnyActive()) {
            return new CameraRelativePose(relX, relY, relZ, 1.0F, worldX, worldY, worldZ);
        }
        double dist = Math.sqrt(relX * relX + relY * relY + relZ * relZ);
        double max = maxSafeRenderDistanceBlocks();
        float scale = 1.0F;
        if (dist > max && dist >= 1.0E-4D) {
            scale = (float) (max / dist);
            relX *= scale;
            relY *= scale;
            relZ *= scale;
        }
        return new CameraRelativePose(relX, relY, relZ, scale, worldX, worldY, worldZ);
    }

    /**
     * Classifies a world-space point (with optional bounding radius) into the near
     * (vanilla depth) vs far (DH LOD depth) bucket.
     */
    public static boolean isNearBucket(double wx, double wy, double wz, double radius,
                                       double camX, double camY, double camZ,
                                       double splitDist, double splitSq) {
        double dx = wx - camX;
        double dy = wy - camY;
        double dz = wz - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (radius <= 0.0D) {
            return distSq <= splitSq;
        }
        double maxReach = splitDist - radius;
        return maxReach > 0.0D && distSq <= maxReach * maxReach;
    }

    /**
     * Creates a camera-relative {@link PoseStack} with the captured level camera rotation
     * baked in (required during {@code AFTER_WEATHER} where ambient ModelView is identity).
     */
    public static PoseStack newCameraRelativePoseStack(Vec3 camera) {
        PoseStack poseStack = new PoseStack();
        var levelRot = RenderHooks.currentLevelRotation();
        if (levelRot != null) {
            poseStack.last().pose().mul(levelRot);
        }
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        return poseStack;
    }

    public record CameraRelativePose(
            double relX, double relY, double relZ,
            float screenScale,
            double trueX, double trueY, double trueZ
    ) {}
}

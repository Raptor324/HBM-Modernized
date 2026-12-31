package com.hbm_m.client.render.far;

import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * Reusable per-frame context passed to {@link LongRangeRenderLayer} implementations.
 * Mutated in place by {@link LongRangePipeline} to avoid per-frame allocations.
 */
@OnlyIn(Dist.CLIENT)
public final class LongRangeContext {

    private Camera camera;
    private PoseStack levelPoseStack;
    private Matrix4f frameProjection;
    private float partialTick;
    private double splitDist;
    private double splitSq;
    private boolean dhActive;
    private boolean filtered;

    void reset(Camera camera, PoseStack levelPoseStack, Matrix4f frameProjection, float partialTick,
               double splitDist, double splitSq, boolean dhActive) {
        this.camera = camera;
        this.levelPoseStack = levelPoseStack;
        this.frameProjection = frameProjection;
        this.partialTick = partialTick;
        this.splitDist = splitDist;
        this.splitSq = splitSq;
        this.dhActive = dhActive;
        this.filtered = dhActive;
    }

    public Camera camera() { return camera; }
    public PoseStack levelPoseStack() { return levelPoseStack; }
    public Matrix4f frameProjection() { return frameProjection; }
    public float partialTick() { return partialTick; }
    public double splitDist() { return splitDist; }
    public double splitSq() { return splitSq; }
    public boolean isDhActive() { return dhActive; }
    public boolean isFiltered() { return filtered; }

    /** Isolated private buffer for 3D meshes (never disturbs global Minecraft renderBuffers). */
    public MultiBufferSource.BufferSource meshBuffers() {
        return RenderHooks.PrivateBuffer.MISSILE_TRACK.get();
    }

    /** Isolated private buffer for NT particles. */
    public MultiBufferSource.BufferSource particleBuffers() {
        return ParticleEngineNT.buffer();
    }

    /** Creates a camera-relative {@link PoseStack} with level rotation baked in. */
    public PoseStack newCameraRelativePoseStack() {
        return LongRangeSpace.newCameraRelativePoseStack(camera.getPosition());
    }
}

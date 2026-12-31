package com.hbm_m.client.render.far;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.client.missile.track.MissileNozzleFlare;
import com.hbm_m.client.missile.track.MissileTrackClient;
import com.hbm_m.client.missile.track.MissileTrackWorldRender;
import com.hbm_m.client.render.shader.ModShaders;
import com.hbm_m.client.render.shader.NtDirectPass;
import com.hbm_m.client.render.shader.ShaderBindResync;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Central orchestrator for all long-range / Distant Horizons-compatible rendering
 * during {@code AFTER_WEATHER}.
 *
 * <p>Manages GL state hygiene, extended projection, DH depth-copy bracketing
 * ({@link DhDepthScope}), Iris/Oculus {@link NtDirectPass} windows, and ordered
 * execution of registered {@link LongRangeRenderLayer}s ({@code OPAQUE_MESH} first,
 * then {@code TRANSLUCENT_PARTICLE}).</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LongRangePipeline {

    private static final List<LongRangeRenderLayer> OPAQUE_LAYERS = new ArrayList<>();
    private static final List<LongRangeRenderLayer> TRANSLUCENT_LAYERS = new ArrayList<>();
    private static final LongRangeContext CONTEXT = new LongRangeContext();
    private static boolean defaultsRegistered = false;

    private LongRangePipeline() {}

    /** Registers a new long-range render layer (idempotent by instance). */
    public static synchronized void register(LongRangeRenderLayer layer) {
        if (layer == null) return;
        List<LongRangeRenderLayer> target = layer.phase() == LongRangeRenderLayer.Phase.OPAQUE_MESH
                ? OPAQUE_LAYERS
                : TRANSLUCENT_LAYERS;
        if (!target.contains(layer)) {
            target.add(layer);
        }
    }

    /** Registers built-in layers (ballistic missile tracks + NT particle engine). */
    public static synchronized void ensureDefaultsRegistered() {
        if (defaultsRegistered) return;
        defaultsRegistered = true;
        register(new MissileTrackRenderLayer());
        register(new ParticleNtRenderLayer());
    }

    public static void renderAfterWeather(Camera camera, PoseStack levelPoseStack,
                                          Matrix4f frameProjection, float partialTick) {
        //? if >=26.1 {
        /*if (!com.hbm_m.platform.legacy.client.LegacyRenderSystem.isOpenGl()) return;
        *///?}
        ensureDefaultsRegistered();

        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isRenderingShadowPass()) return;
        MissileNozzleFlare.engines(partialTick);
        if (!hasAnyLayerContent()) {
            return;
        }

        FarTerrainBackend backend = FarTerrainBackends.active();
        boolean farBackendActive = backend != null;

        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        var prevSort = RenderSystem.getVertexSorting();

        try {
            ShaderBindResync.forceHonestBlendState();
            forceResyncProgram(ModShaders.getNukeCloudShader());
            forceResyncProgram(ModShaders.getNukeAddShader());
            ShaderBindResync.invalidateStaticProgramCache();
            ShaderBindResync.enforceGlProgramConsistency();

            RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
            mainTarget.bindWrite(false);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();

            MultiBufferSource.BufferSource sharedBuffer = Minecraft.getInstance().renderBuffers().bufferSource();
            float splitDist = farBackendActive ? backend.splitDistanceBlocks() : (float) LongRangeSpace.maxSafeRenderDistanceBlocks();
            double splitSq = (double) splitDist * (double) splitDist;
            CONTEXT.reset(camera, levelPoseStack, frameProjection, partialTick, splitDist, splitSq, farBackendActive);

            Matrix4f extProj = farBackendActive
                    ? backend.extendedProjection(frameProjection)
                    : LongRangeSpace.extendedProjection(frameProjection);
            RenderSystem.setProjectionMatrix(extProj, VertexSorting.DISTANCE_TO_ORIGIN);

            if (farBackendActive) {
                sharedBuffer.endBatch();
                if (hasAnyLayerInBucket(CONTEXT, true)) {
                    try {
                        backend.beginFarDepthPass(CONTEXT);
                        renderBucket(CONTEXT, true);
                        sharedBuffer.endBatch();
                        captureMasks(CONTEXT, true, true);
                    } finally {
                        backend.endFarDepthPass();
                    }
                }

                renderBucket(CONTEXT, false);
                sharedBuffer.endBatch();
                captureMasks(CONTEXT, true, false);
            } else {
                renderBucket(CONTEXT, false);
                sharedBuffer.endBatch();
                captureMasks(CONTEXT, false, false);
                ShaderBindResync.restoreVanillaTextureBindings();
            }

            renderPostFlashes(CONTEXT);
            sharedBuffer.endBatch();
        } finally {
            RenderSystem.setProjectionMatrix(prevProj, prevSort);
            RenderSystem.depthMask(prevDepthMask);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            ShaderBindResync.invalidateBlendModeCache();
            ShaderBindResync.restoreVanillaTextureBindings();
            ShaderBindResync.forceIrisDepthColorEnabled();
        }
    }

    private static boolean hasAnyLayerContent() {
        for (int i = 0, n = OPAQUE_LAYERS.size(); i < n; i++) {
            if (OPAQUE_LAYERS.get(i).hasAnyContent()) return true;
        }
        for (int i = 0, n = TRANSLUCENT_LAYERS.size(); i < n; i++) {
            if (TRANSLUCENT_LAYERS.get(i).hasAnyContent()) return true;
        }
        return false;
    }

    private static boolean hasAnyLayerInBucket(LongRangeContext ctx, boolean far) {
        for (int i = 0, n = OPAQUE_LAYERS.size(); i < n; i++) {
            if (OPAQUE_LAYERS.get(i).hasContentInBucket(ctx, far)) return true;
        }
        for (int i = 0, n = TRANSLUCENT_LAYERS.size(); i < n; i++) {
            if (TRANSLUCENT_LAYERS.get(i).hasContentInBucket(ctx, far)) return true;
        }
        return false;
    }

    private static void renderBucket(LongRangeContext ctx, boolean far) {
        renderPhaseList(OPAQUE_LAYERS, ctx, far);
        renderPhaseList(TRANSLUCENT_LAYERS, ctx, far);
    }

    private static void renderPhaseList(List<LongRangeRenderLayer> layers, LongRangeContext ctx, boolean far) {
        for (int i = 0, n = layers.size(); i < n; i++) {
            LongRangeRenderLayer layer = layers.get(i);
            if (!layer.hasAnyContent()) continue;
            if (layer.usesNtDirectPass()) {
                NtDirectPass.begin();
                try {
                    layer.render(ctx, far);
                    ParticleEngineNT.buffer().endBatch();
                } finally {
                    NtDirectPass.end();
                }
            } else {
                layer.render(ctx, far);
            }
        }
    }

    private static void captureMasks(LongRangeContext ctx, boolean filtered, boolean far) {
        for (int i = 0, n = TRANSLUCENT_LAYERS.size(); i < n; i++) {
            LongRangeRenderLayer layer = TRANSLUCENT_LAYERS.get(i);
            if (!layer.hasAnyContent()) continue;
            if (layer.usesNtDirectPass()) {
                NtDirectPass.begin();
                try {
                    layer.captureMask(ctx, filtered, far);
                } finally {
                    NtDirectPass.end();
                }
            } else {
                layer.captureMask(ctx, filtered, far);
            }
        }
    }

    private static void renderPostFlashes(LongRangeContext ctx) {
        for (int i = 0, n = TRANSLUCENT_LAYERS.size(); i < n; i++) {
            LongRangeRenderLayer layer = TRANSLUCENT_LAYERS.get(i);
            if (!layer.hasAnyContent()) continue;
            if (layer.usesNtDirectPass()) {
                NtDirectPass.begin();
                try {
                    layer.renderPostFlash(ctx);
                    ParticleEngineNT.buffer().endBatch();
                } finally {
                    NtDirectPass.end();
                }
            } else {
                layer.renderPostFlash(ctx);
            }
        }
    }

    private static void forceResyncProgram(ShaderInstance shader) {
        if (shader == null) return;
        try {
            ShaderBindResync.ensureFreshBind(shader);
        } catch (Throwable ignored) {}
    }

    // --- Built-in layers -----------------------------------------------------

    private static final class MissileTrackRenderLayer implements LongRangeRenderLayer {
        @Override public Phase phase() { return Phase.OPAQUE_MESH; }

        @Override
        public boolean hasAnyContent() {
            return MissileTrackClient.isEnabled()
                    && MissileTrackClient.entries().iterator().hasNext();
        }

        @Override
        public boolean hasContentInBucket(LongRangeContext ctx, boolean far) {
            return MissileTrackWorldRender.hasTrackInBucket(ctx.partialTick(), ctx.splitSq(), far);
        }

        @Override
        public void render(LongRangeContext ctx, boolean far) {
            double filterSq = ctx.isFiltered() ? ctx.splitSq() : Double.NaN;
            MissileTrackWorldRender.renderFiltered(ctx.partialTick(), filterSq, far);
        }
    }

    private static final class ParticleNtRenderLayer implements LongRangeRenderLayer {
        @Override public Phase phase() { return Phase.TRANSLUCENT_PARTICLE; }
        @Override public boolean usesNtDirectPass() { return true; }

        @Override
        public boolean hasAnyContent() {
            return MissileNozzleFlare.hasAny() || ParticleEngineNT.INSTANCE.hasLegacyRenderableParticles();
        }

        @Override
        public boolean hasContentInBucket(LongRangeContext ctx, boolean far) {
            return MissileNozzleFlare.inBucket(ctx, far) || ParticleEngineNT.INSTANCE.hasParticlesInBucket(ctx.camera(), ctx.splitSq(), far);
        }

        @Override
        public void render(LongRangeContext ctx, boolean far) {
            MissileNozzleFlare.render(ctx, far);
            if (ctx.isFiltered()) {
                ParticleEngineNT.INSTANCE.renderFiltered(
                        ctx.particleBuffers(), ctx.camera(), ctx.partialTick(), ctx.levelPoseStack(),
                        ctx.splitSq(), far);
            } else {
                ParticleEngineNT.INSTANCE.render(
                        ctx.particleBuffers(), ctx.camera(), ctx.partialTick(), ctx.levelPoseStack());
            }
        }

        @Override
        public void renderPostFlash(LongRangeContext ctx) {
            ParticleEngineNT.INSTANCE.renderFlashOnly(
                    ctx.particleBuffers(), ctx.camera(), ctx.partialTick(), ctx.levelPoseStack());
        }

        @Override
        public void captureMask(LongRangeContext ctx, boolean filtered, boolean far) {
            // Superseded by RawNukeCloudPass MRT alpha channel in post-composite.
        }
    }
}

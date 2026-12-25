package com.hbm_m.client.render.far;

import com.hbm_m.client.compat.dh.DhClientState;
import com.hbm_m.client.compat.dh.DhDepthCopy;
import com.hbm_m.client.compat.dh.DhOcclusionGpu;
import com.hbm_m.client.render.shader.ModShaders;
import com.hbm_m.client.render.shader.RawDhDepthCopy;
import com.hbm_m.client.render.shader.ShaderBindResync;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.main.MainRegistry;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Unified lifecycle for copying Distant Horizons {@code DEPTH32F} into the active
 * framebuffer before the far pass and restoring clean vanilla depth afterward.
 *
 * <p>Encapsulates the Iris/Oculus vs vanilla branching so {@link LongRangePipeline}
 * and individual {@link LongRangeRenderLayer} implementations never deal with raw
 * GL depth-copy details.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class DhDepthScope {

    private DhDepthScope() {}

    /**
     * Copies DH LOD depth into the active depth buffer so subsequent far-pass draws
     * depth-test natively against DH terrain. Must be paired with {@link #endFarDepth()}
     * in a {@code finally} block.
     */
    public static void beginFarDepth() {
        copyDepth(
                DhOcclusionGpu.getDhActiveDepthTextureId(),
                DhClientState.depthRow(),
                DhClientState.dhNear(),
                DhClientState.dhFar(),
                DhClientState.dhReverseZ(),
                false,
                DhOcclusionGpu.ditherFadeMaskDistance());
    }

    /** Copies the active {@link FarTerrainBackend}'s LOD depth into the active framebuffer. */
    public static void beginFarDepth(FarTerrainBackend backend) {
        if (backend == null) return;
        copyDepth(
                backend.depthTextureId(),
                backend.depthRow(),
                backend.nearPlane(),
                backend.farPlane(),
                backend.reverseZ(),
                backend.zeroToOne(),
                backend.fadeMaskDist());
    }

    private static void copyDepth(int depthTexId, org.joml.Vector4fc depthRow,
                                  float lodNear, float lodFar,
                                  boolean reverseZ, boolean zeroToOne,
                                  float fadeMaskDist) {
        boolean irisActive = ShaderCompatibilityDetector.isExternalShaderActive();
        if (irisActive) {
            ShaderInstance contentShader = null;
            try {
                contentShader = ModShaders.resolveTexColor();
                if (contentShader != null) {
                    ShaderBindResync.ensureFreshBind(contentShader);
                    contentShader.apply(); // binds shaderpack pipeline FBO
                    ShaderBindResync.forceIrisDepthColorEnabled();
                }
                RawDhDepthCopy.copyIntoBoundFramebuffer(
                        depthTexId, depthRow, lodNear, lodFar, reverseZ, zeroToOne, fadeMaskDist);
            } catch (Throwable t) {
                MainRegistry.LOGGER.info("HBM iris depth copy failed: {}", t.toString());
            } finally {
                if (contentShader != null) {
                    try {
                        contentShader.clear();
                    } catch (Throwable ignored) {}
                }
            }
        } else {
            DhDepthCopy.copyToMain(
                    depthTexId, depthRow, lodNear, lodFar, reverseZ, zeroToOne, fadeMaskDist);
        }
    }

    /** Restores the snapshotted vanilla depth buffer after the far pass completes. */
    public static void endFarDepth() {
        RawDhDepthCopy.restoreBoundDepth();
    }
}

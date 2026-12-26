package com.hbm_m.client.compat.dh;

import com.hbm_m.client.render.shader.ModShaders;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

import org.lwjgl.opengl.GL11;

/**
 * Copies Distant Horizons {@code DEPTH32F} into the main depth buffer.
 *
 * <p>DH composites only LOD color into the main FBO, leaving the main depth
 * buffer at sky depth (1.0) in LOD pixels. This fullscreen pass runs
 * {@code dh_depth_blit} to remap DH's depth from DH clip planes into the
 * extended projection ({@code near=0.05}, {@code far=8e6}) and write
 * {@code gl_FragDepth}, discarding DH sky texels and preserving closer vanilla
 * geometry via {@code GL_LESS}.</p>
 */
public final class DhDepthCopy {

    private DhDepthCopy() {}

    public static void copyToMain(float dhNear, float dhFar) {
        copyToMain(
                DhOcclusionGpu.getDhActiveDepthTextureId(),
                DhClientState.depthRow(),
                dhNear,
                dhFar,
                DhClientState.dhReverseZ(),
                false,
                DhOcclusionGpu.ditherFadeMaskDistance());
    }

    public static void copyToMain(int texId, org.joml.Vector4fc depthRow,
                                  float lodNear, float lodFar,
                                  boolean reverseZ, boolean zeroToOne,
                                  float fadeMaskDist) {
        if (texId <= 0 || lodNear <= 0.0F || lodFar <= lodNear) {
            return;
        }
        ShaderInstance shader = ModShaders.getDhDepthBlitShader();
        if (shader == null) {
            return;
        }
        // External shaderpack active: LOD depth is sampled directly via uDhDepthTex;
        // mixing extended-projection LOD depth into main depth breaks RawScreenSpaceLight.
        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        mc.getMainRenderTarget().bindWrite(false);

        boolean snapshotted = com.hbm_m.client.render.shader.RawDhDepthCopy.snapshotBoundDepth();
        if (!snapshotted) {
            if (Minecraft.useShaderTransparency()) {
                return;
            }
            com.hbm_m.client.render.shader.RawScreenSpaceLight.onBeforeDhDepthBlit();
        }

        GlStateManager._colorMask(false, false, false, false);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LESS);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, texId);
        shader.safeGetUniform("DhDepthRow").set(depthRow.x(), depthRow.y(), depthRow.z(), depthRow.w());
        shader.safeGetUniform("DhFar").set(lodFar);
        shader.safeGetUniform("DhReverseZ").set(reverseZ ? 1.0F : 0.0F);
        shader.safeGetUniform("DhZeroToOne").set(zeroToOne ? 1.0F : 0.0F);
        shader.safeGetUniform("OutNear").set(com.hbm_m.client.render.far.LongRangeSpace.extendedNear());
        shader.safeGetUniform("OutFar").set(com.hbm_m.client.render.far.LongRangeSpace.extendedFar());
        shader.safeGetUniform("DhFadeMaskDist").set(fadeMaskDist);

        com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);

        try {
            com.hbm_m.platform.RenderHooks.drawQuad(-1.0F, -1.0F, 1.0F, 1.0F, 0.0F);
        } finally {
            GlStateManager._colorMask(true, true, true, true);
            RenderSystem.depthFunc(org.lwjgl.opengl.GL43.GL_LEQUAL);
            RenderSystem.setShaderTexture(0, 0);
        }

        com.hbm_m.client.render.shader.DhDepthBlitDiag.onBlitRan(
                texId, lodNear, lodFar, reverseZ, fadeMaskDist);
    }
}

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
        int texId = DhOcclusionGpu.getDhActiveDepthTextureId();
        if (texId <= 0 || dhNear <= 0.0F || dhFar <= dhNear) {
            return;
        }
        ShaderInstance shader = ModShaders.getDhDepthBlitShader();
        if (shader == null) {
            return;
        }
        // Fabulous graphics runs AFTER_WEATHER inside WEATHER_TARGET; copying to
        // main here would break transparencyChain compositing.
        if (Minecraft.useShaderTransparency()) {
            return;
        }
        // External shaderpack active: DH depth is sampled directly via uDhDepthTex;
        // mixing extended-projection DH depth into main depth breaks RawScreenSpaceLight.
        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        mc.getMainRenderTarget().bindWrite(false);

        // Snapshot clean vanilla depth before blitting DH depth; fall back to
        // RawScreenSpaceLight.onBeforeDhDepthBlit() only if snapshot fails.
        if (!com.hbm_m.client.render.shader.RawDhDepthCopy.snapshotBoundDepth()) {
            com.hbm_m.client.render.shader.RawScreenSpaceLight.onBeforeDhDepthBlit();
        }

        // Depth-only write; GL_LESS preserves closer vanilla geometry.
        GlStateManager._colorMask(false, false, false, false);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LESS);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, texId);
        var row = DhClientState.depthRow();
        shader.safeGetUniform("DhDepthRow").set(row.x(), row.y(), row.z(), row.w());
        shader.safeGetUniform("DhFar").set(dhFar);
        // DH depth convention (DH 3.3.1+ without shaderpack = REVERSE_Z) selects
        // decode math and sky discard threshold in dh_depth_blit.fsh.
        shader.safeGetUniform("DhReverseZ").set(DhClientState.dhReverseZ() ? 1.0F : 0.0F);
        // Exact extended projection planes for output depth encoding.
        shader.safeGetUniform("OutNear").set(com.hbm_m.client.compat.dh.DhClientCompat.extendedNear());
        shader.safeGetUniform("OutFar").set(com.hbm_m.client.compat.dh.DhClientCompat.extendedFar());
        // Mask DH dither-fade zone ("Fade Nearby DH LODs") where depth is stochastic noise.
        float fadeMaskDist = DhOcclusionGpu.ditherFadeMaskDistance();
        shader.safeGetUniform("DhFadeMaskDist").set(fadeMaskDist);

        // Without a shaderpack, Oculus may leave GL program 0 bound while vanilla's
        // static cache still considers the shader active.
        com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);

        try {
            com.hbm_m.platform.RenderHooks.drawQuad(-1.0F, -1.0F, 1.0F, 1.0F, 0.0F);
        } finally {
            GlStateManager._colorMask(true, true, true, true);
            RenderSystem.depthFunc(org.lwjgl.opengl.GL43.GL_LEQUAL);
            RenderSystem.setShaderTexture(0, 0);
        }

        // One-frame diagnostic counting discarded vs written texels (silent failure guard).
        com.hbm_m.client.render.shader.DhDepthBlitDiag.onBlitRan(
                texId, dhNear, dhFar, DhClientState.dhReverseZ(), fadeMaskDist);
    }
}

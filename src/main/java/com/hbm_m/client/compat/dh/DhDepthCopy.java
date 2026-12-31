package com.hbm_m.client.compat.dh;

import com.hbm_m.client.render.shader.GlSamplerCompat;
import com.hbm_m.client.render.shader.ModShaders;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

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
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean depthTestWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean[] prevColorMask = new boolean[4];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer mask = stack.malloc(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            for (int i = 0; i < 4; i++) {
                prevColorMask[i] = mask.get(i) != 0;
            }
        }
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevUnit0Tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSampler0 = GlSamplerCompat.getBindingForActiveUnit();

        try {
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
            GlSamplerCompat.bind(0, 0);
            shader.safeGetUniform("DhDepthRow").set(depthRow.x(), depthRow.y(), depthRow.z(), depthRow.w());
            shader.safeGetUniform("DhFar").set(lodFar);
            shader.safeGetUniform("DhReverseZ").set(reverseZ ? 1.0F : 0.0F);
            shader.safeGetUniform("DhZeroToOne").set(zeroToOne ? 1.0F : 0.0F);
            shader.safeGetUniform("OutNear").set(com.hbm_m.client.render.far.LongRangeSpace.extendedNear());
            shader.safeGetUniform("OutFar").set(com.hbm_m.client.render.far.LongRangeSpace.extendedFar());
            shader.safeGetUniform("DhFadeMaskDist").set(fadeMaskDist);

            com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);
            com.hbm_m.platform.RenderHooks.drawQuad(-1.0F, -1.0F, 1.0F, 1.0F, 0.0F);

            com.hbm_m.client.render.shader.DhDepthBlitDiag.onBlitRan(
                    texId, lodNear, lodFar, reverseZ, fadeMaskDist);
        } finally {
            GlSamplerCompat.bind(0, prevSampler0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(prevUnit0Tex);
            GlStateManager._activeTexture(prevActiveTex);
            GlStateManager._colorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);
            RenderSystem.depthMask(prevDepthMask);
            RenderSystem.depthFunc(prevDepthFunc);
            if (depthTestWasEnabled) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
        }
    }
}

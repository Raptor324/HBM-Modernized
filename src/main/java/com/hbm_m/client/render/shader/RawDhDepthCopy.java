package com.hbm_m.client.render.shader;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;

/**
 * COPY OF THE DH DEPTH INTO THE CURRENTLY BOUND Z-BUFFER - the IRIS variant.
 *
 * <p>Under an active pack, a ShaderInstance pass (dh_depth_blit) cannot be
 * used: a shader unknown to Iris gets masked on apply()
 * (DepthColorStorage.disableDepthColor). This class compiles its own raw GL
 * program outside the MC/Iris pipeline and draws a fullscreen quad directly,
 * so the masking does not affect it.</p>
 *
 * <p>Target framebuffer: the caller first applies the particle ExtendedShader
 * (its apply() binds the correct pipeline FB), then we read
 * GL_DRAW_FRAMEBUFFER_BINDING and write the depth there. Conversion from DH
 * clip planes to the extended projection window matches dh_depth_blit.fsh.</p>
 */
public final class RawDhDepthCopy {

    private static int program = -1;
    private static int uDhDepthRow = -1;
    private static int uDhFar = -1;
    private static int uOutNear = -1;
    private static int uOutFar = -1;
    private static int uFadeMaskDist = -1;
    private static int uReverseZ = -1;
    private static int uSampler = -1;

    // One-way session latch for program construction failures (pattern:
    // IrisInstancedShaders.constructionFailed). Deliberately NEVER reset - this
    // class has no pipeline-generation concept. A build that fails here (e.g. a
    // driver rejecting the #version 150 pair) fails permanently; without the
    // latch ensureProgram would re-run the full compile+link on EVERY frame and
    // leak the freshly created shader/program objects each time. Only the Iris
    // path reaches this class, so the latch only disables the DH depth copy for
    // the session.
    private static boolean constructionFailed = false;

    private static int backupDepthTex = -1, backupW = -1, backupH = -1, backupInternalFmt = -1;
    private static int backedUpTargetTex = -1;
    private static boolean backupHasStencil = false;
    private static boolean backupValid = false;
    private static boolean backupSupported = true;

    private RawDhDepthCopy() {}

    /**
     * Snapshots the currently bound draw framebuffer's depth attachment before
     * DH depth is blitted into it, so {@link #restoreBoundDepth()} can restore
     * clean vanilla depth after the far pass.
     */
    public static boolean snapshotBoundDepth() {
        backupValid = false;
        backedUpTargetTex = -1;
        if (!backupSupported) {
            return false;
        }
        int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int targetTex = 0;
        if (drawFbo > 0) {
            int type = GL30.glGetFramebufferAttachmentParameteri(
                    GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
            if (type == GL11.GL_TEXTURE) {
                targetTex = GL30.glGetFramebufferAttachmentParameteri(
                        GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            }
        } else {
            var main = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
            if (main != null) {
                targetTex = main.getDepthTextureId();
            }
        }
        if (targetTex <= 0) {
            return false;
        }

        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int w, h, internalFmt;
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, targetTex);
            w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            internalFmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (w <= 0 || h <= 0) {
                return false;
            }
            if (internalFmt <= 0) {
                internalFmt = GL30.GL_DEPTH_COMPONENT32F;
            }
            if (backupDepthTex != -1 && (backupW != w || backupH != h || backupInternalFmt != internalFmt)) {
                GL11.glDeleteTextures(backupDepthTex);
                backupDepthTex = -1;
            }
            if (backupDepthTex == -1) {
                backupDepthTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, backupDepthTex);
                int format = (internalFmt == GL30.GL_DEPTH24_STENCIL8 || internalFmt == GL30.GL_DEPTH32F_STENCIL8)
                        ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
                int type = (internalFmt == GL30.GL_DEPTH24_STENCIL8) ? GL30.GL_UNSIGNED_INT_24_8
                        : (internalFmt == GL30.GL_DEPTH32F_STENCIL8) ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                        : GL11.GL_FLOAT;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, format, type, (java.nio.ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
                backupW = w;
                backupH = h;
                backupInternalFmt = internalFmt;
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
        }

        boolean hasStencil = backupInternalFmt == GL30.GL_DEPTH24_STENCIL8
                || backupInternalFmt == GL30.GL_DEPTH32F_STENCIL8;
        if (GlShaderUtil.copyDepthTexture2D(targetTex, backupDepthTex, w, h, hasStencil)) {
            backedUpTargetTex = targetTex;
            backupHasStencil = hasStencil;
            backupValid = true;
            return true;
        }
        backupSupported = false;
        return false;
    }

    /** Restores the depth attachment snapshotted by {@link #snapshotBoundDepth()}. */
    public static void restoreBoundDepth() {
        if (!backupValid || backupDepthTex <= 0 || backedUpTargetTex <= 0) {
            backupValid = false;
            return;
        }
        try {
            GlShaderUtil.copyDepthTexture2D(backupDepthTex, backedUpTargetTex, backupW, backupH, backupHasStencil);
        } finally {
            backupValid = false;
            backedUpTargetTex = -1;
        }
    }

    /**
     * The Iris raw path compiles the SAME dh_depth_blit.fsh the vanilla path
     * uses via its ShaderInstance - one source of truth for the clip-plane
     * math. Only the uniform upload differs (glUniform* vs safeGetUniform);
     * the uniform names below are the ones declared in the .fsh file.
     */
    private static final String FSH_RESOURCE =
            "/assets/hbm_m/shaders/core/dh_depth_blit.fsh";

    /** Writes into the ALREADY BOUND draw framebuffer - call after the content shader's apply(). */
    public static void copyIntoBoundFramebuffer(float dhNear, float dhFar, int depthTextureId) {
        if (depthTextureId <= 0 || dhNear <= 0.0F || dhFar <= dhNear) {
            return;
        }
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            if (!ensureProgram() || !RawFullscreenQuad.ensureQuad()) {
                return;
            }

            int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            // Previous unit-0 texture: restore THAT one, not raw zero. Previously,
            // after this pass TU0 was left with an empty texture while the
            // GlStateManager cache was live, so subsequent vanilla _bindTexture
            // calls were no-ops and later draws (particles) sampled "nothing"
            // (black squares).
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            int prevUnit0Tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            GlStateManager._colorMask(false, false, false, false);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            // Write only closer depth: vanilla geometry in the pixel is kept,
            // sky (1.0) is replaced with the LOD.
            RenderSystem.depthFunc(GL11.GL_LESS);
            RenderSystem.disableCull();

            GlStateManager._glUseProgram(program);
            var row = com.hbm_m.client.compat.dh.DhClientState.depthRow();
            GL20.glUniform4f(uDhDepthRow, row.x(), row.y(), row.z(), row.w());
            GL20.glUniform1f(uDhFar, dhFar);
            GL20.glUniform1f(uOutNear, com.hbm_m.client.compat.dh.DhClientCompat.extendedNear());
            GL20.glUniform1f(uOutFar, com.hbm_m.client.compat.dh.DhClientCompat.extendedFar());
            float fadeMaskDist = com.hbm_m.client.compat.dh.DhOcclusionGpu.ditherFadeMaskDistance();
            GL20.glUniform1f(uFadeMaskDist, fadeMaskDist);
            boolean reverseZ = com.hbm_m.client.compat.dh.DhClientState.dhReverseZ();
            GL20.glUniform1f(uReverseZ, reverseZ ? 1.0F : 0.0F);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(depthTextureId);
            GL20.glUniform1i(uSampler, 0);

            boolean snapshotted = snapshotBoundDepth();

            RawFullscreenQuad.draw();

            // Only signal RawScreenSpaceLight if depth snapshot/restore was unavailable;
            // otherwise restoreBoundDepth() restores clean vanilla depth after the far pass.
            if (!snapshotted) {
                RawScreenSpaceLight.markDhBlittedInDepth0();
            }
            // One-frame diagnostic: silent no-op detector (same fsh logic).
            DhDepthBlitDiag.onBlitRan(depthTextureId, dhNear, dhFar, reverseZ, fadeMaskDist);

            // Restore: put back the PREVIOUS unit-0 texture (feedback), then state -
            // all through the managed API so the cache stays honest.
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(prevUnit0Tex);
            GlStateManager._colorMask(true, true, true, true);
            RenderSystem.depthFunc(GL43.GL_LEQUAL);
            if (cullWasEnabled) {
                RenderSystem.enableCull();
            }
            GlStateManager._glUseProgram(prevProgram);
            GlStateManager._activeTexture(prevActiveTex);
        } finally {
            GlStateManager._glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
        }
    }

    public static void destroy() {
        if (program != -1) {
            GL20.glDeleteProgram(program);
            program = -1;
        }
        if (backupDepthTex != -1) {
            GL11.glDeleteTextures(backupDepthTex);
            backupDepthTex = -1;
        }
        backupValid = false;
        backedUpTargetTex = -1;
        constructionFailed = false;
    }

    private static boolean ensureProgram() {
        if (constructionFailed) {
            return false; // latched - never retry the compile/link per frame
        }
        if (program != -1 && GL20.glIsProgram(program)) {
            return true;
        }
        String fsh = GlShaderUtil.loadResource(RawDhDepthCopy.class, FSH_RESOURCE);
        int newProgram = GlShaderUtil.createRasterProgram(RawFullscreenQuad.FULLSCREEN_VSH, fsh, java.util.Map.of(0, "Position"), "RawDhDepthCopy");
        if (newProgram == 0) {
            constructionFailed = true;
            return false;
        }
        uDhDepthRow = GL20.glGetUniformLocation(newProgram, "DhDepthRow");
        uDhFar = GL20.glGetUniformLocation(newProgram, "DhFar");
        uOutNear = GL20.glGetUniformLocation(newProgram, "OutNear");
        uOutFar = GL20.glGetUniformLocation(newProgram, "OutFar");
        uFadeMaskDist = GL20.glGetUniformLocation(newProgram, "DhFadeMaskDist");
        uReverseZ = GL20.glGetUniformLocation(newProgram, "DhReverseZ");
        uSampler = GL20.glGetUniformLocation(newProgram, "Sampler0");
        program = newProgram;
        return true;
    }
}

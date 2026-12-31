package com.hbm_m.client.render.shader;

import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

/**
 * Copies DH/Voxy far-terrain depth into the currently bound depth buffer on the Iris path.
 *
 * <p>Under an active shaderpack, a vanilla {@code ShaderInstance} pass ({@code dh_depth_blit})
 * cannot be used because shaders unknown to Iris get masked on {@code apply()}
 * ({@code DepthColorStorage.disableDepthColor}). This class compiles its own raw GL program
 * outside the MC/Iris pipeline and draws a fullscreen quad directly.</p>
 *
 * <p>Target framebuffer: the caller first applies the content {@code ExtendedShader}
 * (whose {@code apply()} binds the active pipeline FBO), after which this class snapshots
 * and writes into the bound {@code GL_DRAW_FRAMEBUFFER_BINDING}. Clip-plane math matches
 * {@code dh_depth_blit.fsh}.</p>
 */
public final class RawDhDepthCopy {

    private static final int MAX_CONSECUTIVE_BACKUP_FAILURES = 4;

    private static int program = -1;
    private static int uDhDepthRow = -1;
    private static int uDhFar = -1;
    private static int uOutNear = -1;
    private static int uOutFar = -1;
    private static int uFadeMaskDist = -1;
    private static int uReverseZ = -1;
    private static int uZeroToOne = -1;
    private static int uSampler = -1;

    // Latches program compile/link failures across frames so a broken shader is not
    // recompiled every frame; cleared on explicit teardown in destroy() (reload / disconnect).
    private static boolean constructionFailed = false;

    private static int backupDepthTex = -1, backupW = -1, backupH = -1, backupInternalFmt = -1;
    private static int backedUpTargetTex = -1;
    private static int cachedTargetTex = -1, cachedMainW = -1, cachedMainH = -1;
    private static long cachedPipelineGen = -1L;
    private static boolean backupHasStencil = false;
    private static boolean backupValid = false;
    private static boolean backupSupported = true;
    private static int consecutiveBackupFailures = 0;
    private static boolean restoreFailureLogged = false;

    private RawDhDepthCopy() {}

    /**
     * Snapshots the currently bound draw framebuffer's depth attachment before
     * LOD depth is blitted into it, so {@link #restoreBoundDepth()} can restore
     * clean vanilla depth after the far pass.
     */
    public static boolean snapshotBoundDepth() {
        backupValid = false;
        backedUpTargetTex = -1;

        long pipelineGen = IrisExtendedShaderAccess.getPipelineGeneration();
        if (pipelineGen != cachedPipelineGen) {
            // Shaderpack reload or pipeline rebuild can alter depth attachments or recover from transient errors.
            invalidateDimensionCache();
            cachedPipelineGen = pipelineGen;
            backupSupported = true;
            consecutiveBackupFailures = 0;
            restoreFailureLogged = false;
        }
        if (!backupSupported) {
            return false;
        }

        int targetTex = queryBoundDepthTexture();
        if (targetTex <= 0) {
            return false;
        }

        var mainTarget = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
        int mainW = mainTarget != null ? mainTarget.width : -1;
        int mainH = mainTarget != null ? mainTarget.height : -1;

        boolean usedCachedDims = targetTex == cachedTargetTex
                && mainW == cachedMainW
                && mainH == cachedMainH
                && backupDepthTex != -1
                && backupW > 0
                && backupH > 0;

        if (!usedCachedDims && !refreshBackupTexture(targetTex, mainW, mainH, pipelineGen)) {
            return false;
        }

        boolean hasStencil = isDepthStencilFormat(backupInternalFmt);
        boolean copied = GlShaderUtil.copyDepthTexture2D(targetTex, backupDepthTex, backupW, backupH, hasStencil);

        // If cached dimensions went stale (e.g., in-place texture reallocation keeping the same GL ID),
        // invalidate the cache, re-query targetTex metadata, and retry once.
        if (!copied && usedCachedDims) {
            invalidateDimensionCache();
            if (refreshBackupTexture(targetTex, mainW, mainH, pipelineGen)) {
                hasStencil = isDepthStencilFormat(backupInternalFmt);
                copied = GlShaderUtil.copyDepthTexture2D(targetTex, backupDepthTex, backupW, backupH, hasStencil);
            }
        }

        if (copied) {
            backedUpTargetTex = targetTex;
            backupHasStencil = hasStencil;
            backupValid = true;
            consecutiveBackupFailures = 0;
            return true;
        }

        invalidateDimensionCache();
        if (++consecutiveBackupFailures >= MAX_CONSECUTIVE_BACKUP_FAILURES) {
            backupSupported = false;
            MainRegistry.LOGGER.warn(
                    "[HBM-M] RawDhDepthCopy: depth snapshot copy failed {} times consecutively; disabling depth backup until next reload",
                    consecutiveBackupFailures);
        }
        return false;
    }

    /** Restores the depth attachment snapshotted by {@link #snapshotBoundDepth()}. */
    public static void restoreBoundDepth() {
        if (!backupValid || backupDepthTex <= 0 || backedUpTargetTex <= 0) {
            backupValid = false;
            return;
        }
        try {
            boolean restored = GlShaderUtil.copyDepthTexture2D(
                    backupDepthTex, backedUpTargetTex, backupW, backupH, backupHasStencil);
            if (!restored) {
                invalidateDimensionCache();
                RawScreenSpaceLight.markDhBlittedInDepth0();
                if (!restoreFailureLogged) {
                    restoreFailureLogged = true;
                    MainRegistry.LOGGER.warn(
                            "[HBM-M] RawDhDepthCopy: failed to restore snapshotted depth buffer (src={}, dst={}, {}x{})",
                            backupDepthTex, backedUpTargetTex, backupW, backupH);
                }
            }
        } finally {
            backupValid = false;
            backedUpTargetTex = -1;
        }
    }

    private static int queryBoundDepthTexture() {
        int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (drawFbo > 0) {
            int type = GL30.glGetFramebufferAttachmentParameteri(
                    GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
            if (type == GL11.GL_TEXTURE) {
                return GL30.glGetFramebufferAttachmentParameteri(
                        GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            }
            return 0;
        }
        var main = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
        return main != null ? main.getDepthTextureId() : 0;
    }

    private static boolean refreshBackupTexture(int targetTex, int mainW, int mainH, long pipelineGen) {
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, targetTex);
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            int internalFmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (w <= 0 || h <= 0) {
                return false;
            }
            if (internalFmt <= 0) {
                internalFmt = GL30.GL_DEPTH_COMPONENT32F;
            } else if (internalFmt == GL30.GL_DEPTH_STENCIL) {
                // Unsized GL_DEPTH_STENCIL cannot be paired with GL_DEPTH_COMPONENT/GL_FLOAT;
                // normalize to GL_DEPTH24_STENCIL8 so glTexImage2D and glBlitFramebuffer stay spec-valid.
                internalFmt = GL30.GL_DEPTH24_STENCIL8;
            }

            if (backupDepthTex != -1 && (backupW != w || backupH != h || backupInternalFmt != internalFmt)) {
                GL11.glDeleteTextures(backupDepthTex);
                backupDepthTex = -1;
            }
            if (backupDepthTex == -1) {
                backupDepthTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, backupDepthTex);
                boolean isDepthStencil = isDepthStencilFormat(internalFmt);
                int format = isDepthStencil ? GL30.GL_DEPTH_STENCIL : GL30.GL_DEPTH_COMPONENT;
                int type = (internalFmt == GL30.GL_DEPTH24_STENCIL8) ? GL30.GL_UNSIGNED_INT_24_8
                        : (internalFmt == GL30.GL_DEPTH32F_STENCIL8) ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                        : GL11.GL_FLOAT;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, format, type, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                backupW = w;
                backupH = h;
                backupInternalFmt = internalFmt;
            }
            cachedTargetTex = targetTex;
            cachedMainW = mainW;
            cachedMainH = mainH;
            cachedPipelineGen = pipelineGen;
            return true;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
        }
    }

    private static boolean isDepthStencilFormat(int internalFmt) {
        return internalFmt == GL30.GL_DEPTH24_STENCIL8
                || internalFmt == GL30.GL_DEPTH32F_STENCIL8;
    }

    private static void invalidateDimensionCache() {
        cachedTargetTex = -1;
        cachedMainW = -1;
        cachedMainH = -1;
    }

    /**
     * Shares {@code dh_depth_blit.fsh} with the vanilla {@code ShaderInstance} path so both paths
     * stay on one source of truth for clip-plane conversion.
     */
    private static final String FSH_RESOURCE =
            "/assets/hbm_m/shaders/core/dh_depth_blit.fsh";

    /** Writes into the currently bound draw framebuffer (call after the content shader's apply()). */
    public static void copyIntoBoundFramebuffer(float dhNear, float dhFar, int depthTextureId) {
        copyIntoBoundFramebuffer(
                depthTextureId,
                com.hbm_m.client.compat.dh.DhClientState.depthRow(),
                dhNear,
                dhFar,
                com.hbm_m.client.compat.dh.DhClientState.dhReverseZ(),
                false,
                com.hbm_m.client.compat.dh.DhOcclusionGpu.ditherFadeMaskDistance());
    }

    /** Backend-agnostic LOD depth copy into the currently bound draw framebuffer. */
    public static void copyIntoBoundFramebuffer(int depthTextureId, org.joml.Vector4fc depthRow,
                                                float lodNear, float lodFar,
                                                boolean reverseZ, boolean zeroToOne,
                                                float fadeMaskDist) {
        if (depthTextureId <= 0 || lodNear <= 0.0F || lodFar <= lodNear) {
            return;
        }
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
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
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevUnit0Tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSampler0 = GlSamplerCompat.getBindingForActiveUnit();
        try {
            if (!ensureProgram() || !RawFullscreenQuad.ensureQuad()) {
                return;
            }

            GlStateManager._colorMask(false, false, false, false);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LESS);
            RenderSystem.disableCull();

            GlStateManager._glUseProgram(program);
            GL20.glUniform4f(uDhDepthRow, depthRow.x(), depthRow.y(), depthRow.z(), depthRow.w());
            GL20.glUniform1f(uDhFar, lodFar);
            GL20.glUniform1f(uOutNear, com.hbm_m.client.render.far.LongRangeSpace.extendedNear());
            GL20.glUniform1f(uOutFar, com.hbm_m.client.render.far.LongRangeSpace.extendedFar());
            GL20.glUniform1f(uFadeMaskDist, fadeMaskDist);
            GL20.glUniform1f(uReverseZ, reverseZ ? 1.0F : 0.0F);
            GL20.glUniform1f(uZeroToOne, zeroToOne ? 1.0F : 0.0F);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(depthTextureId);
            GlSamplerCompat.bind(0, GlSamplerCompat.nearestClampSampler());
            GL20.glUniform1i(uSampler, 0);

            boolean snapshotted = snapshotBoundDepth();

            RawFullscreenQuad.draw();

            if (!snapshotted) {
                RawScreenSpaceLight.markDhBlittedInDepth0();
            }
            DhDepthBlitDiag.onBlitRan(depthTextureId, lodNear, lodFar, reverseZ, fadeMaskDist);
        } finally {
            GlSamplerCompat.bind(0, prevSampler0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(prevUnit0Tex);
            GlStateManager._colorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);
            RenderSystem.depthMask(prevDepthMask);
            RenderSystem.depthFunc(prevDepthFunc);
            if (depthTestWasEnabled) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cullWasEnabled) RenderSystem.enableCull(); else RenderSystem.disableCull();
            GlStateManager._glUseProgram(prevProgram);
            GlStateManager._activeTexture(prevActiveTex);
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
        backupW = -1;
        backupH = -1;
        backupInternalFmt = -1;
        backupHasStencil = false;
        backupValid = false;
        backedUpTargetTex = -1;
        invalidateDimensionCache();
        cachedPipelineGen = -1L;
        backupSupported = true;
        consecutiveBackupFailures = 0;
        restoreFailureLogged = false;
        constructionFailed = false;
    }

    private static boolean ensureProgram() {
        if (constructionFailed) {
            return false; // latched until destroy() so a broken shader is not recompiled every frame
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
        uZeroToOne = GL20.glGetUniformLocation(newProgram, "DhZeroToOne");
        uSampler = GL20.glGetUniformLocation(newProgram, "Sampler0");
        program = newProgram;
        return true;
    }
}

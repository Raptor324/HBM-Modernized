package com.hbm_m.client.render.lod;

import java.nio.ByteBuffer;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.client.render.far.FarTerrainBackend;
import com.hbm_m.client.render.shader.GlSamplerCompat;
import com.hbm_m.client.render.shader.GlShaderUtil;
import com.hbm_m.client.render.shader.IrisExtendedShaderAccess;
import com.hbm_m.client.render.shader.RawFullscreenQuad;
import com.hbm_m.client.render.shader.ShaderBindResync;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * High-precision far-projection depth scope for Nucleus Pass 2 ({@link NucleusFarLodPass}).
 *
 * <p>Uses {@code farNear = [4..16]} and {@code farFar = max(4096, lodFar * 1.1)} instead of
 * {@code 0.05..8e6}, giving 160x-320x higher 24-bit depth resolution at 150-2000 blocks and
 * eliminating z-fighting on machine bases and thin lattice trusses.</p>
 *
 * <p>Before Pass 2, remaps {@code min(vanillaDepth, lodDepth)} into {@code [farNear, farFar]}
 * (writing {@code 0.0} for nearby vanilla geometry closer than {@code farNear} so distant
 * machines never bleed through nearby walls). After Pass 2:
 * <ul>
 *   <li>Vanilla/Sodium: restores the bit-exact snapshotted vanilla depth buffer.</li>
 *   <li>Iris/Oculus + DH: merges far machine pixels into DH's {@code DEPTH32F} texture at
 *       their exact 3D distance before restoring vanilla {@code depthtex0}, so Iris deferred
 *       lighting/fog/clouds/sky treat distant machines as true DH geometry (tower tops never
 *       get overwritten by sky).</li>
 *   <li>Iris/Oculus without DH depth: preserves vanilla depth and writes {@code 0.99995}
 *       (non-sky) where far machine pixels drew so deferred shading lights them cleanly.</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class FarLodDepthScope {

    private static final String REMAP_FSH = """
            #version 150
            uniform sampler2D uVanillaDepth;
            uniform sampler2D uLodDepth;
            uniform vec4 uVanillaDepthRow;
            uniform vec4 uLodDepthRow;
            uniform float uLodFar;
            uniform float uLodReverseZ;
            uniform float uLodZeroToOne;
            uniform float uLodFadeMaskDist;
            uniform float uHasLodDepth;
            uniform float uFarNear;
            uniform float uFarFar;
            in vec2 uv;
            out vec4 fragColor;
            void main() {
                float distVan = 1.0e20;
                float dVan = texture(uVanillaDepth, uv).r;
                if (dVan < 0.999999) {
                    float ndcVan = dVan * 2.0 - 1.0;
                    float invW = dot(uVanillaDepthRow, vec4(uv * 2.0 - 1.0, ndcVan, 1.0));
                    if (invW > 1.0e-6) {
                        distVan = 1.0 / invW;
                    }
                }
                float distLod = 1.0e20;
                if (uHasLodDepth > 0.5) {
                    float dLod = texture(uLodDepth, uv).r;
                    bool rev = uLodReverseZ > 0.5;
                    if (rev ? (dLod > 0.0) : (dLod < 1.0)) {
                        float ndcLod = (uLodZeroToOne > 0.5) ? dLod : (dLod * 2.0 - 1.0);
                        float invW = dot(uLodDepthRow, vec4(uv * 2.0 - 1.0, ndcLod, 1.0));
                        if (invW > 1.0 / uLodFar) {
                            float dl = 1.0 / invW;
                            if (dl >= uLodFadeMaskDist) {
                                // Small positive bias so machine bases resting at y=0 sit cleanly on DH floor
                                distLod = dl * 1.0004 + 0.04;
                            }
                        }
                    }
                }
                float dist = min(distVan, distLod);
                if (dist >= uFarFar) {
                    gl_FragDepth = 1.0;
                } else if (dist <= uFarNear) {
                    gl_FragDepth = 0.0;
                } else {
                    float winZ = (uFarFar / (uFarFar - uFarNear)) * (1.0 - uFarNear / dist);
                    gl_FragDepth = clamp(winZ, 0.0, 1.0);
                }
                fragColor = vec4(0.0);
            }
            """;

    private static final String MERGE_DH_FSH = """
            #version 150
            uniform sampler2D uPreDepth;
            uniform sampler2D uPostDepth;
            uniform float uFarNear;
            uniform float uFarFar;
            uniform float uDhNear;
            uniform float uDhFar;
            uniform float uDhReverseZ;
            uniform float uDhZeroToOne;
            in vec2 uv;
            out vec4 fragColor;
            void main() {
                float dPre = texture(uPreDepth, uv).r;
                float dPost = texture(uPostDepth, uv).r;
                if (dPost >= dPre - 1.0e-6 || dPost >= 0.999999) {
                    discard;
                }
                float denom = 1.0 - dPost * ((uFarFar - uFarNear) / uFarFar);
                float dist = uFarNear / max(denom, 1.0e-6);
                float fn = uDhFar * uDhNear / max(uDhFar - uDhNear, 1.0e-3);
                bool rev = uDhReverseZ > 0.5;
                float outD;
                if (uDhZeroToOne > 0.5) {
                    if (rev) {
                        outD = (uDhNear / max(uDhFar - uDhNear, 1.0e-3)) * (uDhFar / dist - 1.0);
                    } else {
                        outD = (uDhFar / max(uDhFar - uDhNear, 1.0e-3)) * (1.0 - uDhNear / dist);
                    }
                } else {
                    float ndc;
                    if (rev) {
                        ndc = (uDhNear / max(uDhFar - uDhNear, 1.0e-3)) * (2.0 * uDhFar / dist - 1.0) - 1.0;
                        // Standard OpenGL reverse-Z mapped to [0,1] window depth: winZ = fn / dist - near/(far-near)
                        outD = clamp(fn / dist - uDhNear / max(uDhFar - uDhNear, 1.0e-3), 0.0, 1.0);
                    } else {
                        ndc = (uDhFar + uDhNear) / max(uDhFar - uDhNear, 1.0e-3) - (2.0 * fn) / dist;
                        outD = clamp(ndc * 0.5 + 0.5, 0.0, 1.0);
                    }
                }
                gl_FragDepth = clamp(outD, 0.0, 1.0);
                fragColor = vec4(0.0);
            }
            """;

    private static final String MERGE_VANILLA_FSH = """
            #version 150
            uniform sampler2D uBackupDepth;
            uniform sampler2D uPreDepth;
            uniform sampler2D uPostDepth;
            in vec2 uv;
            out vec4 fragColor;
            void main() {
                float dBack = texture(uBackupDepth, uv).r;
                if (dBack < 0.999999) {
                    gl_FragDepth = dBack;
                } else {
                    float dPre = texture(uPreDepth, uv).r;
                    float dPost = texture(uPostDepth, uv).r;
                    gl_FragDepth = (dPost < dPre - 1.0e-6 && dPost < 0.999999) ? 0.99995 : 1.0;
                }
                fragColor = vec4(0.0);
            }
            """;

    private static int remapProg = -1;
    private static int uRemapVanTex, uRemapLodTex, uRemapVanRow, uRemapLodRow;
    private static int uRemapLodFar, uRemapLodRevZ, uRemapLodZ2O, uRemapFadeMask, uRemapHasLod;
    private static int uRemapFarNear, uRemapFarFar;

    private static int mergeDhProg = -1;
    private static int uMdhPreTex, uMdhPostTex, uMdhFarNear, uMdhFarFar, uMdhDhNear, uMdhDhFar, uMdhRevZ, uMdhZ2O;

    private static int mergeVanProg = -1;
    private static int uMvanBackTex, uMvanPreTex, uMvanPostTex;

    private static boolean shaderBuildFailed = false;

    private static int backupDepthTex = -1;
    private static int prePassDepthTex = -1;
    private static int postPassDepthTex = -1;
    private static int scratchW = -1, scratchH = -1, scratchFmt = -1;
    private static boolean scratchHasStencil = false;
    private static int dhMergeFbo = -1;

    private static final Matrix4f scratchInvProj = new Matrix4f();
    private static final Vector4f scratchVanRow = new Vector4f();

    // Active scope state
    private static boolean active = false;
    private static int targetDepthTex = -1;
    private static int targetDrawFbo = -1;
    private static boolean activeIris = false;
    private static int activeDhDepthTex = -1;
    private static float activeFarNear = 8.0F;
    private static float activeFarFar = 8192.0F;
    private static float activeDhNear = 8.0F;
    private static float activeDhFar = 4096.0F;
    private static boolean activeDhRevZ = false;
    private static boolean activeDhZ2O = false;
    private static float savedFogStart = 0.0F;
    private static float savedFogEnd = 0.0F;
    private static boolean fogOverridden = false;

    private FarLodDepthScope() {}

    /** Computes a high-precision far near-plane in blocks (strictly inside any unloaded chunk). */
    public static float computeFarNear(FarTerrainBackend backend) {
        float split = backend != null ? backend.splitDistanceBlocks() : 128.0F;
        return Math.max(4.0F, Math.min(16.0F, split * 0.25F));
    }

    /** Computes the far clip plane in blocks covering the active LOD backend. */
    public static float computeFarFar(FarTerrainBackend backend) {
        float lodFar = backend != null ? backend.farPlane() : 4096.0F;
        return Math.max(4096.0F, Math.min(32768.0F, lodFar * 1.15F));
    }

    /**
     * Builds a far perspective projection preserving the exact X, Y, W (FOV, zoom, bob, roll)
     * of {@code frameProj} with clip planes {@code [farNear, farFar]}.
     */
    public static Matrix4f buildFarProjection(Matrix4fc frameProj, float farNear, float farFar) {
        float a = (farFar + farNear) / (farFar - farNear);
        float b = -2.0F * farNear * farFar / (farFar - farNear);
        return new Matrix4f(frameProj)
                .m02(a * frameProj.m03())
                .m12(a * frameProj.m13())
                .m22(a * frameProj.m23())
                .m32(a * frameProj.m33() + b);
    }

    /**
     * Prepares the active FBO depth buffer for Pass 2 and overrides vanilla short fog with
     * far-horizon fog. Must be paired with {@link #end()} in a {@code finally} block.
     */
    public static boolean begin(FarTerrainBackend backend, Matrix4fc vanillaProj, float farNear, float farFar) {
        //? if >=26.1 {
        /*return false;
        *///?} else {
        active = false;
        fogOverridden = false;
        if (backend == null || vanillaProj == null || shaderBuildFailed) return false;
        if (!ensurePrograms() || !RawFullscreenQuad.ensureQuad()) return false;

        boolean irisActive = ShaderCompatibilityDetector.isExternalShaderActive();
        int boundFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int depthTex = -1;

        if (irisActive) {
            ShaderInstance packShader = IrisExtendedShaderAccess.getBlockShader(false);
            if (packShader != null) {
                try {
                    ShaderBindResync.ensureFreshBind(packShader);
                    packShader.apply();
                    ShaderBindResync.forceIrisDepthColorEnabled();
                    boundFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                    depthTex = queryBoundDepthTexture(boundFbo);
                } catch (Throwable ignored) {
                } finally {
                    try { packShader.clear(); } catch (Throwable ignored) {}
                }
            }
            if (depthTex <= 0) {
                boundFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                depthTex = queryBoundDepthTexture(boundFbo);
            }
        } else {
            Minecraft mc = Minecraft.getInstance();
            mc.getMainRenderTarget().bindWrite(false);
            boundFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            depthTex = mc.getMainRenderTarget().getDepthTextureId();
        }

        if (depthTex <= 0) return false;
        if (!ensureScratchTextures(depthTex, irisActive)) return false;

        // Snapshot untouched vanilla depth
        if (!GlShaderUtil.copyDepthTexture2D(depthTex, backupDepthTex, scratchW, scratchH, scratchHasStencil)) {
            return false;
        }

        // Compute inverse(vanillaProj) row 3 for exact linear depth decode
        scratchInvProj.set(vanillaProj).invert().getRow(3, scratchVanRow);
        if (!scratchVanRow.isFinite()) return false;

        int lodDepthTex = backend.depthTextureId();
        Vector4fc lodRow = backend.depthRow();
        boolean hasLod = lodDepthTex > 0 && backend.farPlane() > backend.nearPlane()
                && (lodRow.x() != 0.0F || lodRow.y() != 0.0F || lodRow.z() != 0.0F || lodRow.w() != 0.0F);

        // Run high-precision combined depth remap into the target FBO
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, boundFbo);
            runRemapPass(backupDepthTex, lodDepthTex, hasLod, lodRow,
                    backend.farPlane(), backend.reverseZ(), backend.zeroToOne(), backend.fadeMaskDist(),
                    farNear, farFar);
            if (irisActive) {
                GlShaderUtil.copyDepthTexture2D(depthTex, prePassDepthTex, scratchW, scratchH, scratchHasStencil);
            }
        } finally {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
        }

        // Extend fog for non-Iris vanilla block_lit shader so distant machines aren't drowned in vanilla RD fog
        if (!irisActive) {
            savedFogStart = RenderSystem.getShaderFogStart();
            savedFogEnd = RenderSystem.getShaderFogEnd();
            float dhFar = Math.max(512.0F, backend.farPlane());
            RenderSystem.setShaderFogStart(Math.max(savedFogStart, dhFar * 0.45F));
            RenderSystem.setShaderFogEnd(Math.max(savedFogEnd, dhFar * 0.98F));
            fogOverridden = true;
        }

        targetDepthTex = depthTex;
        targetDrawFbo = boundFbo;
        activeIris = irisActive;
        activeDhDepthTex = (irisActive && hasLod && "distant_horizons".equals(backend.id())) ? lodDepthTex : -1;
        activeFarNear = farNear;
        activeFarFar = farFar;
        activeDhNear = backend.nearPlane();
        activeDhFar = backend.farPlane();
        activeDhRevZ = backend.reverseZ();
        activeDhZ2O = backend.zeroToOne();
        active = true;
        return true;
        //?}
    }

    /** Restores clean vanilla depth (and merges far machine depth into DH/Iris under shaderpacks). */
    public static void end() {
        //? if <26.1 {
        if (fogOverridden) {
            RenderSystem.setShaderFogStart(savedFogStart);
            RenderSystem.setShaderFogEnd(savedFogEnd);
            fogOverridden = false;
        }
        if (!active) return;
        active = false;

        try {
            if (!activeIris) {
                GlShaderUtil.copyDepthTexture2D(backupDepthTex, targetDepthTex, scratchW, scratchH, scratchHasStencil);
                return;
            }
            // Under Iris: snapshot post-Pass-2 depth to detect pixels written by far machines
            boolean copiedPost = GlShaderUtil.copyDepthTexture2D(
                    targetDepthTex, postPassDepthTex, scratchW, scratchH, scratchHasStencil);
            if (!copiedPost) {
                GlShaderUtil.copyDepthTexture2D(backupDepthTex, targetDepthTex, scratchW, scratchH, scratchHasStencil);
                return;
            }

            if (activeDhDepthTex > 0 && mergeDhProg > 0) {
                // Merge far machine depths into DH's DEPTH32F texture at exact 3D DH-projection distance,
                // then restore bit-exact vanilla depth into depthtex0.
                mergeIntoDhDepthTexture(activeDhDepthTex);
                GlShaderUtil.copyDepthTexture2D(backupDepthTex, targetDepthTex, scratchW, scratchH, scratchHasStencil);
            } else if (mergeVanProg > 0) {
                // Non-DH Iris pack or Voxy: preserve vanilla depth and mark far machine pixels non-sky (0.99995).
                mergeIntoVanillaDepthFbo(targetDrawFbo);
            } else {
                GlShaderUtil.copyDepthTexture2D(backupDepthTex, targetDepthTex, scratchW, scratchH, scratchHasStencil);
            }
        } catch (Throwable ignored) {
            try {
                GlShaderUtil.copyDepthTexture2D(backupDepthTex, targetDepthTex, scratchW, scratchH, scratchHasStencil);
            } catch (Throwable ignored2) {}
        }
        //?}
    }

    /** Releases GL programs, scratch depth textures, and FBO on resource reload / disconnect. */
    public static void destroy() {
        //? if <26.1 {
        if (remapProg > 0) { GL20.glDeleteProgram(remapProg); remapProg = -1; }
        if (mergeDhProg > 0) { GL20.glDeleteProgram(mergeDhProg); mergeDhProg = -1; }
        if (mergeVanProg > 0) { GL20.glDeleteProgram(mergeVanProg); mergeVanProg = -1; }
        if (dhMergeFbo > 0) { GL30.glDeleteFramebuffers(dhMergeFbo); dhMergeFbo = -1; }
        deleteScratchTextures();
        scratchW = -1;
        scratchH = -1;
        scratchFmt = -1;
        scratchHasStencil = false;
        shaderBuildFailed = false;
        active = false;
        fogOverridden = false;
        //?}
    }

    //? if <26.1 {
    private static int queryBoundDepthTexture(int drawFbo) {
        if (drawFbo > 0) {
            int type = GL30.glGetFramebufferAttachmentParameteri(
                    GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
            if (type == GL11.GL_TEXTURE) {
                return GL30.glGetFramebufferAttachmentParameteri(
                        GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            }
        }
        var main = Minecraft.getInstance().getMainRenderTarget();
        return main != null ? main.getDepthTextureId() : -1;
    }

    private static boolean ensureScratchTextures(int sourceDepthTex, boolean needIrisExtra) {
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceDepthTex);
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            int fmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (w <= 0 || h <= 0) return false;
            if (fmt <= 0) fmt = GL30.GL_DEPTH_COMPONENT32F;
            else if (fmt == GL30.GL_DEPTH_STENCIL) fmt = GL30.GL_DEPTH24_STENCIL8;

            boolean dimsChanged = (w != scratchW || h != scratchH || fmt != scratchFmt);
            if (dimsChanged) {
                deleteScratchTextures();
                scratchW = w;
                scratchH = h;
                scratchFmt = fmt;
                scratchHasStencil = (fmt == GL30.GL_DEPTH24_STENCIL8 || fmt == GL30.GL_DEPTH32F_STENCIL8);
            }
            if (backupDepthTex <= 0) {
                backupDepthTex = allocDepthTex(w, h, fmt);
            }
            if (needIrisExtra) {
                if (prePassDepthTex <= 0) prePassDepthTex = allocDepthTex(w, h, fmt);
                if (postPassDepthTex <= 0) postPassDepthTex = allocDepthTex(w, h, fmt);
            }
            return backupDepthTex > 0;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
        }
    }

    private static int allocDepthTex(int w, int h, int internalFmt) {
        int id = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        boolean isDS = (internalFmt == GL30.GL_DEPTH24_STENCIL8 || internalFmt == GL30.GL_DEPTH32F_STENCIL8);
        int format = isDS ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
        int type = (internalFmt == GL30.GL_DEPTH24_STENCIL8) ? GL30.GL_UNSIGNED_INT_24_8
                : (internalFmt == GL30.GL_DEPTH32F_STENCIL8) ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                : GL11.GL_FLOAT;
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, format, type, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return id;
    }

    private static void deleteScratchTextures() {
        if (backupDepthTex > 0) { GL11.glDeleteTextures(backupDepthTex); backupDepthTex = -1; }
        if (prePassDepthTex > 0) { GL11.glDeleteTextures(prePassDepthTex); prePassDepthTex = -1; }
        if (postPassDepthTex > 0) { GL11.glDeleteTextures(postPassDepthTex); postPassDepthTex = -1; }
    }

    private static boolean ensurePrograms() {
        if (remapProg > 0) return true;
        if (shaderBuildFailed) return false;
        Map<Integer, String> attribs = Map.of(0, "Position");
        remapProg = GlShaderUtil.createRasterProgram(RawFullscreenQuad.FULLSCREEN_VSH, REMAP_FSH, attribs, "HBM_FarLodDepthRemap");
        if (remapProg <= 0) {
            shaderBuildFailed = true;
            return false;
        }
        uRemapVanTex = GL20.glGetUniformLocation(remapProg, "uVanillaDepth");
        uRemapLodTex = GL20.glGetUniformLocation(remapProg, "uLodDepth");
        uRemapVanRow = GL20.glGetUniformLocation(remapProg, "uVanillaDepthRow");
        uRemapLodRow = GL20.glGetUniformLocation(remapProg, "uLodDepthRow");
        uRemapLodFar = GL20.glGetUniformLocation(remapProg, "uLodFar");
        uRemapLodRevZ = GL20.glGetUniformLocation(remapProg, "uLodReverseZ");
        uRemapLodZ2O = GL20.glGetUniformLocation(remapProg, "uLodZeroToOne");
        uRemapFadeMask = GL20.glGetUniformLocation(remapProg, "uLodFadeMaskDist");
        uRemapHasLod = GL20.glGetUniformLocation(remapProg, "uHasLodDepth");
        uRemapFarNear = GL20.glGetUniformLocation(remapProg, "uFarNear");
        uRemapFarFar = GL20.glGetUniformLocation(remapProg, "uFarFar");

        mergeDhProg = GlShaderUtil.createRasterProgram(RawFullscreenQuad.FULLSCREEN_VSH, MERGE_DH_FSH, attribs, "HBM_FarLodMergeDh");
        if (mergeDhProg > 0) {
            uMdhPreTex = GL20.glGetUniformLocation(mergeDhProg, "uPreDepth");
            uMdhPostTex = GL20.glGetUniformLocation(mergeDhProg, "uPostDepth");
            uMdhFarNear = GL20.glGetUniformLocation(mergeDhProg, "uFarNear");
            uMdhFarFar = GL20.glGetUniformLocation(mergeDhProg, "uFarFar");
            uMdhDhNear = GL20.glGetUniformLocation(mergeDhProg, "uDhNear");
            uMdhDhFar = GL20.glGetUniformLocation(mergeDhProg, "uDhFar");
            uMdhRevZ = GL20.glGetUniformLocation(mergeDhProg, "uDhReverseZ");
            uMdhZ2O = GL20.glGetUniformLocation(mergeDhProg, "uDhZeroToOne");
        }

        mergeVanProg = GlShaderUtil.createRasterProgram(RawFullscreenQuad.FULLSCREEN_VSH, MERGE_VANILLA_FSH, attribs, "HBM_FarLodMergeVan");
        if (mergeVanProg > 0) {
            uMvanBackTex = GL20.glGetUniformLocation(mergeVanProg, "uBackupDepth");
            uMvanPreTex = GL20.glGetUniformLocation(mergeVanProg, "uPreDepth");
            uMvanPostTex = GL20.glGetUniformLocation(mergeVanProg, "uPostDepth");
        }
        return true;
    }

    private static void runRemapPass(int vanTex, int lodTex, boolean hasLod, Vector4fc lodRow,
                                     float lodFar, boolean lodRevZ, boolean lodZ2O, float fadeMaskDist,
                                     float farNear, float farFar) {
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevProg = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean[] prevColorMask = readColorMask();

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp0 = GlSamplerCompat.getBindingForActiveUnit();
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp1 = GlSamplerCompat.getBindingForActiveUnit();

        try {
            GL11.glColorMask(false, false, false, false);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_ALWAYS);
            GL11.glDisable(GL11.GL_CULL_FACE);

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, vanTex);
            GlSamplerCompat.bind(0, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, hasLod ? lodTex : vanTex);
            GlSamplerCompat.bind(1, 0);

            GL20.glUseProgram(remapProg);
            GL20.glUniform1i(uRemapVanTex, 0);
            GL20.glUniform1i(uRemapLodTex, 1);
            GL20.glUniform4f(uRemapVanRow, scratchVanRow.x, scratchVanRow.y, scratchVanRow.z, scratchVanRow.w);
            GL20.glUniform4f(uRemapLodRow, lodRow.x(), lodRow.y(), lodRow.z(), lodRow.w());
            GL20.glUniform1f(uRemapLodFar, lodFar);
            GL20.glUniform1f(uRemapLodRevZ, lodRevZ ? 1.0F : 0.0F);
            GL20.glUniform1f(uRemapLodZ2O, lodZ2O ? 1.0F : 0.0F);
            GL20.glUniform1f(uRemapFadeMask, fadeMaskDist);
            GL20.glUniform1f(uRemapHasLod, hasLod ? 1.0F : 0.0F);
            GL20.glUniform1f(uRemapFarNear, farNear);
            GL20.glUniform1f(uRemapFarFar, farFar);

            RawFullscreenQuad.draw();
        } finally {
            GL20.glUseProgram(prevProg);
            GlVaoSafety.bindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlSamplerCompat.bind(1, prevSamp1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlSamplerCompat.bind(0, prevSamp0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
            GL11.glColorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);
            GL11.glDepthMask(prevDepthMask);
            GL11.glDepthFunc(prevDepthFunc);
            if (prevDepthTest) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (prevCull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
        }
    }

    private static void mergeIntoDhDepthTexture(int dhTexId) {
        if (dhMergeFbo <= 0) {
            dhMergeFbo = GL30.glGenFramebuffers();
        }
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevProg = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean[] prevColorMask = readColorMask();

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp0 = GlSamplerCompat.getBindingForActiveUnit();
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp1 = GlSamplerCompat.getBindingForActiveUnit();

        try {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, dhMergeFbo);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, dhTexId, 0);
            GL11.glDrawBuffer(GL11.GL_NONE);
            if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                return;
            }
            GL11.glColorMask(false, false, false, false);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_ALWAYS);
            GL11.glDisable(GL11.GL_CULL_FACE);

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prePassDepthTex);
            GlSamplerCompat.bind(0, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, postPassDepthTex);
            GlSamplerCompat.bind(1, 0);

            GL20.glUseProgram(mergeDhProg);
            GL20.glUniform1i(uMdhPreTex, 0);
            GL20.glUniform1i(uMdhPostTex, 1);
            GL20.glUniform1f(uMdhFarNear, activeFarNear);
            GL20.glUniform1f(uMdhFarFar, activeFarFar);
            GL20.glUniform1f(uMdhDhNear, activeDhNear);
            GL20.glUniform1f(uMdhDhFar, activeDhFar);
            GL20.glUniform1f(uMdhRevZ, activeDhRevZ ? 1.0F : 0.0F);
            GL20.glUniform1f(uMdhZ2O, activeDhZ2O ? 1.0F : 0.0F);

            RawFullscreenQuad.draw();
        } finally {
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL20.glUseProgram(prevProg);
            GlVaoSafety.bindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlSamplerCompat.bind(1, prevSamp1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlSamplerCompat.bind(0, prevSamp0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
            GL11.glColorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);
            GL11.glDepthMask(prevDepthMask);
            GL11.glDepthFunc(prevDepthFunc);
            if (prevDepthTest) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (prevCull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
        }
    }

    private static void mergeIntoVanillaDepthFbo(int drawFbo) {
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevProg = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean prevDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean[] prevColorMask = readColorMask();

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp0 = GlSamplerCompat.getBindingForActiveUnit();
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp1 = GlSamplerCompat.getBindingForActiveUnit();
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        int prevTex2 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSamp2 = GlSamplerCompat.getBindingForActiveUnit();

        try {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            GL11.glColorMask(false, false, false, false);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_ALWAYS);
            GL11.glDisable(GL11.GL_CULL_FACE);

            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, backupDepthTex);
            GlSamplerCompat.bind(0, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prePassDepthTex);
            GlSamplerCompat.bind(1, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, postPassDepthTex);
            GlSamplerCompat.bind(2, 0);

            GL20.glUseProgram(mergeVanProg);
            GL20.glUniform1i(uMvanBackTex, 0);
            GL20.glUniform1i(uMvanPreTex, 1);
            GL20.glUniform1i(uMvanPostTex, 2);

            RawFullscreenQuad.draw();
        } finally {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL20.glUseProgram(prevProg);
            GlVaoSafety.bindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GlSamplerCompat.bind(2, prevSamp2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlSamplerCompat.bind(1, prevSamp1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlSamplerCompat.bind(0, prevSamp0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
            GL11.glColorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);
            GL11.glDepthMask(prevDepthMask);
            GL11.glDepthFunc(prevDepthFunc);
            if (prevDepthTest) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (prevCull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
        }
    }

    private static boolean[] readColorMask() {
        boolean[] out = new boolean[4];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer mask = stack.malloc(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            for (int i = 0; i < 4; i++) out[i] = mask.get(i) != 0;
        }
        return out;
    }
    //?}
}

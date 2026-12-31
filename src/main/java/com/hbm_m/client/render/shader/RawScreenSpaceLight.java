package com.hbm_m.client.render.shader;

import com.hbm_m.client.compat.dh.DhClientState;
import com.hbm_m.client.compat.dh.DhOcclusionGpu;
import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.client.render.debug.NucleusFrameCapture;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryStack;

import java.nio.*;
import java.util.HashMap;
import java.util.Map;

/**
 * Screen-space nuclear explosion post-pass renderer.
 * Injected at TAIL finalizeLevelRendering (Iris/Oculus), rendering directly into
 * the Minecraft main render target with soft shadows, normal derivation, 3D shockwave,
 * obstacle-wrapping volumetric godrays, and atmospheric glow.
 */
public final class RawScreenSpaceLight {
    private RawScreenSpaceLight() {}

    private static float intensity() { return com.hbm_m.config.ModClothConfig.get().graphicEffects.nukeLightIntensity; }
    private static float cinematics() { return com.hbm_m.config.ModClothConfig.get().graphicEffects.nukeCinematics; }
    private static float haloStrength() { return com.hbm_m.config.ModClothConfig.get().graphicEffects.nukeHaloStrength; }
    private static boolean postBlastDustEnabled() {
        var gfx = com.hbm_m.config.ModClothConfig.get().graphicEffects;
        return !gfx.disableNukeEffects && gfx.nukePostBlastDust;
    }

    private static final float NORMAL_SCALE = 1.0F;
    private static final boolean DEBUG_REPLACE = Boolean.getBoolean("hbm.screenSpaceLight.debugReplace");
    private static final boolean SOLID_ADD = Boolean.getBoolean("hbm.screenSpaceLight.solidAdd");

    private static int program = -1, fbo = -1, fboAttachedColorTex = -1, fboAttachedW = -1, fboAttachedH = -1;
    private static int uDepthTex0Loc = -1, uDhDepthTexLoc = -1, uVanillaReverseZLoc = -1, uDhReverseZLoc = -1, uDhZeroToOneLoc = -1, uDhPresentLoc = -1;
    private static int uDhDepthRowLoc = -1, uDhFarLoc = -1, uDhFadeDistLoc = -1, uProjLoc = -1, uProjInvLoc = -1;
    private static int uModelViewLoc = -1, uModelViewInvLoc = -1, uCamPosLoc = -1, uSourcesLoc = -1;
    private static int uSourceCountLoc = -1, uSrcRadiusLoc = -1, uVanillaFarLoc = -1, uIntensityLoc = -1;
    private static int uHaloStrengthLoc = -1;
    private static int uHeatScaleLoc = -1, uResolutionLoc = -1, uNormalScaleLoc = -1, uDebugReplaceLoc = -1;
    private static int uSolidAddLoc = -1, uSrcShockLoc = -1, uSceneColorLoc = -1, uHasSceneLoc = -1, uSceneInPlaceLoc = -1, uCineLoc = -1;
    private static int uLightEnabledLoc = -1;
    private static int uDustEnabledLoc = -1;
    private static int uSrcExtraLoc = -1, uSrcLightTintLoc = -1, uTimeLoc = -1;
    private static int uMissileLightsLoc = -1, uMissileColorsLoc = -1, uMissileLightCountLoc = -1;
    private static int uCloudColorTexLoc = -1, uCloudDistTexLoc = -1, uHasCloudLayerLoc = -1;
    private static int uCloudBloomTexLoc = -1, uHasCloudBloomLoc = -1;
    private static int uTraceTexLoc = -1, uHasTraceTexLoc = -1;
    private static int uCamBlockModLoc = -1;

    // Half-resolution shadow/godray trace + separable depth-aware bilateral blur resources
    private static int traceProgram = -1, blurProgram = -1;
    private static int traceFboA = -1, traceFboB = -1, traceTexA = -1, traceTexB = -1;
    private static int traceW = -1, traceH = -1;
    private static boolean traceSupported = true;
    private static int tDepthTex0Loc = -1, tDhDepthTexLoc = -1, tVanillaReverseZLoc = -1, tDhReverseZLoc = -1, tDhZeroToOneLoc = -1, tDhPresentLoc = -1;
    private static int tDhDepthRowLoc = -1, tDhFarLoc = -1, tDhFadeDistLoc = -1;
    private static int tProjLoc = -1, tProjInvLoc = -1, tModelViewLoc = -1, tModelViewInvLoc = -1, tCamPosLoc = -1;
    private static int tSourcesLoc = -1, tSourceCountLoc = -1, tSrcRadiusLoc = -1;
    private static int tVanillaFarLoc = -1, tHeatScaleLoc = -1, tDhBlittedInDepth0Loc = -1, tResolutionLoc = -1;
    private static int bInputTexLoc = -1, bDirectionLoc = -1;

    private static int sceneTex = -1, sceneTexW = -1, sceneTexH = -1, sceneTexInternalFormat = -1;
    private static boolean sceneCopySupported = true;
    private static int sceneCopyFailures = 0;
    private static final int MAX_COPY_FAILURES = 8;
    private static final int[] FBO_DRAW_BUFFERS = {GL30.GL_COLOR_ATTACHMENT0};

    private static volatile boolean latched = false;
    private static final int MAX_CONSECUTIVE_FAILURES = 60;
    private static int consecutiveFailures;

    private static final FloatBuffer projBuf = directFloats(16), projInvBuf = directFloats(16);
    private static final FloatBuffer modelViewBuf = directFloats(16), modelViewInvBuf = directFloats(16);
    private static float camX, camY, camZ;
    private static float camBlockModX, camBlockModY, camBlockModZ;
    private static volatile boolean headSnapshotValid;
    private static final Matrix4f hbmProj = new Matrix4f(), hbmProjInv = new Matrix4f(), hbmMv = new Matrix4f(), hbmMvInv = new Matrix4f();
    private static boolean frameVanillaReverseZ = false;
    private static boolean frameClipZeroToOne = false;

    private static final Matrix4f vanillaCapturedProj = new Matrix4f();
    private static final Matrix4f vanillaCapturedMv = new Matrix4f();
    private static volatile boolean vanillaMatricesValid = false;

    private static int cleanDepthTex = -1, cleanDepthW = -1, cleanDepthH = -1, cleanDepthInternalFormat = -1;
    private static boolean cleanDepthSnapshotValid = false;
    private static boolean depthCopySupported = true;
    private static int depthCopyFailures = 0;
    private static boolean dhBlittedThisFrame = false;
    private static int uDhBlittedInDepth0Loc = -1;

    private static FloatBuffer directFloats(int floats) {
        return ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }
    private static void setMat(FloatBuffer buf, Matrix4f mat) {
        buf.clear(); mat.get(buf); buf.limit(16).position(0);
    }

    private record Inputs(int colorTexture, int width, int height, int depthTexture,
                          int dhTexture, float dhNear, float dhFar,
                          boolean dhReverseZ, boolean dhZeroToOne,
                          org.joml.Vector4fc dhDepthRow, float dhFadeDist) {}

    /** Config + system-property gate for nuclear world lighting. */
    private static boolean isLightEnabled() {
        var gfx = com.hbm_m.config.ModClothConfig.get().graphicEffects;
        return !latched
                && !gfx.disableNukeEffects
                && gfx.screenSpaceLightFill
                && !"false".equalsIgnoreCase(System.getProperty("hbm.screenSpaceLight", "true"));
    }

    /** True when RawScreenSpaceLight has permanently disabled itself for the session. */
    public static boolean isLatched() {
        return latched;
    }

    /** True when either lighting or offscreen mushroom clouds need matrix capture / post-composite. */
    private static boolean isEnabled() {
        return !latched && (isLightEnabled() || RawNukeCloudPass.isActive());
    }

    /** Legacy mask helper (superseded by RawNukeCloudPass MRT alpha). */
    public static boolean isMaskNeeded() {
        return false;
    }

    public static void drawIfReady() {
        //? if >=26.1 {
        /*if (!com.hbm_m.platform.legacy.client.LegacyRenderSystem.isOpenGl()) return;
        *///?}
        if (!isEnabled()) return;
        long currentRenderFrame = com.hbm_m.client.render.IrisShadowBatchCollector.renderFrame();
        if (currentRenderFrame > 0 && lastDrawnRenderFrame == currentRenderFrame) {
            return;
        }
        frameCounter++;
        try {
            int sourceCount = NukeLightTracker.collectAndTrackSources();
            int missileLightCount = NukeLightTracker.getMissileLightCount();
            boolean hasLiveCloud = RawNukeCloudPass.isActive()
                    && com.hbm_m.particle.nt.ParticleEngineNT.INSTANCE.hasLiveNukeTorex();
            boolean nukeLightActive = isLightEnabled() && sourceCount > 0;
            boolean missileLightActive = isLightEnabled() && missileLightCount > 0;
            boolean lightActive = nukeLightActive || missileLightActive;
            if (!lightActive && !hasLiveCloud) {
                noteOnce("no-sources", "no live NukeTorex or missile light sources - pass idle");
                return;
            }
            Inputs inputs = resolveTailInputs();
            if (inputs == null) return;
            if (!ensureProgram() || !RawFullscreenQuad.ensureQuad()) { latch("program/quad init failed"); return; }
            if (!fillFrameMatrices()) return;

            if (!loggedFirstDraw) {
                loggedFirstDraw = true;
                MainRegistry.LOGGER.info("RawScreenSpaceLight: FIRST LIGHT frame #{}: {}x{} colorTex={} depthTex={} | sources={} src0={} cam=({}, {}, {}) camDist={} radius0={} intensity={} lightActive={} hasCloud={} | lift={} normalScale={} | DH: tex={} near={} far={} reverseZ={} present={} | headSnap={} revZ={} zero2One={} debugReplace={}",
                        frameCounter, inputs.width(), inputs.height(), inputs.colorTexture(), inputs.depthTexture(), sourceCount, NukeLightTracker.src0String(), camX, camY, camZ, NukeLightTracker.camDist0(camX, camY, camZ), NukeLightTracker.getSrcRadius()[0], intensity(), lightActive, hasLiveCloud, NukeLightTracker.LIGHT_SOURCE_LIFT, NORMAL_SCALE, inputs.dhTexture(), inputs.dhNear(), inputs.dhFar(), inputs.dhReverseZ(), inputs.dhTexture() > 0, headSnapshotValid, frameVanillaReverseZ, frameClipZeroToOne, DEBUG_REPLACE);
            } else if (frameCounter % STATE_EVERY_FRAMES == 0) {
                MainRegistry.LOGGER.info("RawScreenSpaceLight: state frame #{}: drawn={} skipped={} lastSkip={} sources={} src0={} cam=({}, {}, {}) camDist={} radius0={} snap={} dh=(tex={}, near={}, far={}, revZ={}, present={})",
                        frameCounter, framesDrawn, framesSkipped, lastSkipReason, sourceCount, NukeLightTracker.src0String(), camX, camY, camZ, NukeLightTracker.camDist0(camX, camY, camZ), NukeLightTracker.getSrcRadius()[0], headSnapshotValid, inputs.dhTexture(), inputs.dhNear(), inputs.dhFar(), inputs.dhReverseZ(), inputs.dhTexture() > 0);
            }
            NucleusFrameCapture.recordEvent("LIGHT_PASS_SCREEN_PRE", null, null);
            draw(inputs, nukeLightActive, missileLightActive, hasLiveCloud);
            NucleusFrameCapture.recordEvent("LIGHT_PASS_SCREEN_POST", null, null);
            lastDrawnRenderFrame = currentRenderFrame;
            framesDrawn++; consecutiveFailures = 0;
        } catch (Throwable t) {
            consecutiveFailures++;
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                latched = true; MainRegistry.LOGGER.warn("RawScreenSpaceLight: " + consecutiveFailures + " consecutive frame failures - permanently disabled:", t);
            } else if (consecutiveFailures == 1) {
                MainRegistry.LOGGER.warn("RawScreenSpaceLight: frame failed - retrying (up to " + MAX_CONSECUTIVE_FAILURES + " in a row):", t);
            } else if (consecutiveFailures % 10 == 0) {
                MainRegistry.LOGGER.warn("RawScreenSpaceLight: {} frames failed in a row (last: {})", consecutiveFailures, t.toString());
            }
        } finally {
            cleanDepthSnapshotValid = false;
            dhBlittedThisFrame = false;
            headSnapshotValid = false;
            vanillaMatricesValid = false;
            RawNukeCloudPass.resetFrame();
        }
    }

    private static void latch(String reason) { latched = true; MainRegistry.LOGGER.warn("RawScreenSpaceLight: permanently disabled after failure: {}", reason); }

    private static final Map<String, Boolean> notedOnce = new HashMap<>();
    private static long frameCounter, framesDrawn, framesSkipped;
    // Render-frame stamp of the last successful draw; guards against a double draw
    // when drawIfReady() is invoked from more than one hook in the same frame.
    private static long lastDrawnRenderFrame = -1L;
    private static String lastSkipReason = "(none)";
    private static boolean loggedFirstDraw;
    private static final long ALWAYS_LOG_FRAMES = 10, SKIP_RESURFACE_FRAMES = 3600, STATE_EVERY_FRAMES = 1200;

    private static void noteOnce(String key, String message) { if (notedOnce.putIfAbsent(key, Boolean.TRUE) == null) MainRegistry.LOGGER.info("RawScreenSpaceLight [{}]: {}", key, message); }

    private static Inputs skipFrame(String reason) {
        lastSkipReason = reason; framesSkipped++;
        if (frameCounter <= ALWAYS_LOG_FRAMES || frameCounter % SKIP_RESURFACE_FRAMES == 0 || notedOnce.putIfAbsent("skip:" + reason, Boolean.TRUE) == null) {
            MainRegistry.LOGGER.info("RawScreenSpaceLight: frame #{} skipped ({}), retry next frame", frameCounter, reason);
        }
        return null;
    }

    public static void captureFrameMatrices() {
        headSnapshotValid = false;
        if (!isEnabled()) return;
        try {
            Matrix4fc proj = IrisReflectionBridge.getGbufferProjection();
            Matrix4fc mv = IrisReflectionBridge.getGbufferModelView();
            if (proj == null || mv == null) return;
            storeFrameMatrices(proj, mv, true);
            headSnapshotValid = true;
            noteOnce("head-snap-ok", "HEAD matrix snapshot captured - TAIL draws with pre-composite matrices");
        } catch (Throwable t) {
            noteOnce("head-capture-failed", "HEAD matrix capture failed (" + t + ") - TAIL will resolve its own");
        }
    }

    /**
     * Captures the clean vanilla projection and modelView matrices for the current frame
     * when no external Iris/Oculus shaderpack is active.
     */
    public static void captureVanillaFrameMatrices(Matrix4fc proj, Matrix4fc mv) {
        if (!isEnabled() || proj == null || mv == null) {
            return;
        }
        vanillaCapturedProj.set(proj);
        vanillaCapturedMv.set(mv);
        vanillaMatricesValid = true;
        if (!ShaderCompatibilityDetector.isExternalShaderActive()) {
            storeFrameMatrices(vanillaCapturedProj, vanillaCapturedMv, false);
            headSnapshotValid = true;
        }
    }

    /** Fills the hbm* matrices, their FloatBuffers and the camera position from the frame matrices. */
    private static void storeFrameMatrices(Matrix4fc proj, Matrix4fc mv, boolean fromIris) {
        hbmProj.set(proj);
        frameVanillaReverseZ = false;
        frameClipZeroToOne = false;
        //? if >=26.1 {
        /*boolean zZeroToOne = com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
        frameClipZeroToOne = !fromIris && zZeroToOne;
        if (!fromIris) {
            // Vanilla 26.3 renders with Reverse-Z depth; Iris 1.11.7 already runs MatrixUtils.undoRevZ
            // on gbufferProjection and uses Forward-Z depth when a shaderpack is active.
            boolean projRevZ = (hbmProj.m22() * hbmProj.m23()) <= 0.0F;
            frameVanillaReverseZ = projRevZ;
            if (projRevZ) {
                if (zZeroToOne) {
                    hbmProj.set(new Matrix4f(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -2, 0, 0, 0, 1, 1).mul(hbmProj));
                } else {
                    hbmProj.m02(-hbmProj.m02()).m12(-hbmProj.m12()).m22(-hbmProj.m22()).m32(-hbmProj.m32());
                }
            }
        }
        *///?}
        setMat(projBuf, hbmProj);
        hbmProjInv.set(hbmProj).invert(); setMat(projInvBuf, hbmProjInv);
        hbmMv.set(mv); setMat(modelViewBuf, hbmMv);
        hbmMvInv.set(mv).invert(); setMat(modelViewInvBuf, hbmMvInv);
        net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        camX = (float) cam.x; camY = (float) cam.y; camZ = (float) cam.z;
        double bx = Math.floor(cam.x), by = Math.floor(cam.y), bz = Math.floor(cam.z);
        camBlockModX = (float) (Math.floorMod((long) bx, 64L) + (cam.x - bx));
        camBlockModY = (float) (Math.floorMod((long) by, 64L) + (cam.y - by));
        camBlockModZ = (float) (Math.floorMod((long) bz, 64L) + (cam.z - bz));
    }

    /**
     * Called from DhDepthCopy.copyToMain() right BEFORE it writes extended-projection
     * DH depth into mainRenderTarget's depth buffer.
     * If nuclear sources are active, copies the clean vanilla depth texture so
     * RawScreenSpaceLight can read uncorrupted vanilla depth in uDepthTex0.
     */
    public static void onBeforeDhDepthBlit() {
        cleanDepthSnapshotValid = false;
        dhBlittedThisFrame = true;
        if (!isEnabled() || !depthCopySupported) return;
        if (NukeLightTracker.collectAndTrackSources() <= 0 && NukeLightTracker.getMissileLightCount() <= 0) return;

        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        if (main == null) return;
        int srcDepth = main.getDepthTextureId();
        int w = main.width, h = main.height;
        if (srcDepth <= 0 || w <= 0 || h <= 0) return;

        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, srcDepth);
            int internalFmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (internalFmt <= 0) {
                internalFmt = GL30.GL_DEPTH_COMPONENT32F;
            } else if (internalFmt == GL30.GL_DEPTH_STENCIL) {
                // Unsized GL_DEPTH_STENCIL cannot be paired with GL_DEPTH_COMPONENT/GL_FLOAT.
                internalFmt = GL30.GL_DEPTH24_STENCIL8;
            }

            if (cleanDepthTex != -1 && (cleanDepthW != w || cleanDepthH != h || cleanDepthInternalFormat != internalFmt)) {
                GL11.glDeleteTextures(cleanDepthTex);
                cleanDepthTex = -1;
            }
            if (cleanDepthTex == -1) {
                cleanDepthTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, cleanDepthTex);
                boolean isDepthStencil = (internalFmt == GL30.GL_DEPTH24_STENCIL8
                        || internalFmt == GL30.GL_DEPTH32F_STENCIL8);
                int format = isDepthStencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
                int type = (internalFmt == GL30.GL_DEPTH24_STENCIL8) ? GL30.GL_UNSIGNED_INT_24_8
                        : (internalFmt == GL30.GL_DEPTH32F_STENCIL8) ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                        : GL11.GL_FLOAT;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, format, type, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                cleanDepthW = w;
                cleanDepthH = h;
                cleanDepthInternalFormat = internalFmt;
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
        }

        boolean hasStencil = cleanDepthInternalFormat == GL30.GL_DEPTH24_STENCIL8
                || cleanDepthInternalFormat == GL30.GL_DEPTH32F_STENCIL8;
        if (GlShaderUtil.copyDepthTexture2D(srcDepth, cleanDepthTex, w, h, hasStencil)) {
            cleanDepthSnapshotValid = true;
            depthCopyFailures = 0;
        } else {
            depthCopyFailures++;
            if (depthCopyFailures >= MAX_COPY_FAILURES) {
                depthCopySupported = false;
                MainRegistry.LOGGER.warn("RawScreenSpaceLight: depth texture copy failed {} times - using shader-side DH blit filter", depthCopyFailures);
            }
        }
    }

    /**
     * Called from RawDhDepthCopy after a successful Iris-path blit: the bound
     * pipeline FB depth (which is what the main RT depth texture holds at TAIL)
     * now carries dh_depth_blit-encoded pixels (EXTENDED projection near=0.05 /
     * far=8e6), so the TAIL pass must run the isBlittedDhDepth guard on
     * uDepthTex0 and re-route those pixels to the DH layer instead of decoding
     * them with the pack's frame projection.
     */
    public static void markDhBlittedInDepth0() {
        dhBlittedThisFrame = true;
    }

    private static Inputs resolveTailInputs() throws Throwable {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        int color = main.getColorTextureId(), width = main.width, height = main.height;
        int depth = (cleanDepthSnapshotValid && cleanDepthTex > 0) ? cleanDepthTex : main.getDepthTextureId();
        if (color <= 0 || depth <= 0 || width <= 0 || height <= 0) return skipFrame("main RT invalid: color=" + color + " depth=" + depth + " " + width + "x" + height);
        int dhTex = -1;
        float dhNear = 0.05F, dhFar = 4096.0F, dhFadeDist = 0.0F;
        boolean dhReverseZ = false, dhZeroToOne = false;
        org.joml.Vector4fc dhDepthRow = com.hbm_m.client.render.far.FarTerrainBackend.ZERO_ROW;
        com.hbm_m.client.render.far.FarTerrainBackend backend = com.hbm_m.client.render.far.FarTerrainBackends.active();
        if (backend != null) {
            int candidate = backend.depthTextureId();
            if (candidate > 0) {
                dhTex = candidate;
                dhNear = backend.nearPlane();
                dhFar = backend.farPlane();
                dhReverseZ = backend.reverseZ();
                dhZeroToOne = backend.zeroToOne();
                dhDepthRow = backend.depthRow();
                dhFadeDist = backend.fadeMaskDist();
                if (!(dhNear > 0.0F) || !(dhFar > dhNear)) {
                    dhTex = -1;
                    noteOnce("lod-params-invalid", backend.id() + " clip params invalid: near=" + dhNear + " far=" + dhFar + " - LOD layer OFF");
                }
            } else {
                noteOnce("lod-tex-missing", backend.id() + " active but returned depth texture id " + candidate);
            }
        } else {
            noteOnce("lod-inactive", "no active FarTerrainBackend - LOD layer OFF");
        }
        return new Inputs(color, width, height, depth, dhTex, dhNear, dhFar, dhReverseZ, dhZeroToOne, dhDepthRow, dhFadeDist);
    }

    private static boolean fillFrameMatrices() throws Throwable {
        if (headSnapshotValid) return true;
        if (ShaderCompatibilityDetector.isExternalShaderActive()) {
            Matrix4fc proj = IrisReflectionBridge.getGbufferProjection();
            Matrix4fc mv = IrisReflectionBridge.getGbufferModelView();
            if (proj != null && mv != null) {
                storeFrameMatrices(proj, mv, true);
                return true;
            }
        }
        if (vanillaMatricesValid) {
            storeFrameMatrices(vanillaCapturedProj, vanillaCapturedMv, false);
            return true;
        }
        Matrix4f rsProj = com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix();
        // RenderSystem.getModelViewMatrix() is IDENTITY during world rendering on 1.20.1
        // (no camera pitch/yaw), which would pin the effect to a fixed screen corner.
        // FrameViewState keeps the real camera rotation instead.
        Matrix4f basisMv = com.hbm_m.client.render.FrameViewState.viewBasisRotation();
        if (rsProj != null && basisMv != null) {
            storeFrameMatrices(rsProj, basisMv, false);
            return true;
        }
        skipFrame("no valid frame matrices (neither Iris nor Vanilla)");
        return false;
    }

    private static void draw(Inputs in, boolean nukeLightActive, boolean missileLightActive, boolean hasLiveCloud) {
        boolean lightActive = nukeLightActive || missileLightActive;
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthTestWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE), blendWasEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST), stencilWasEnabled = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        int prevBlendSrcRgb = GL11.glGetInteger(GL20.GL_BLEND_SRC_RGB), prevBlendDstRgb = GL11.glGetInteger(GL20.GL_BLEND_DST_RGB), prevBlendSrcAlpha = GL11.glGetInteger(GL20.GL_BLEND_SRC_ALPHA), prevBlendDstAlpha = GL11.glGetInteger(GL20.GL_BLEND_DST_ALPHA);
        int prevBlendEqRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB), prevBlendEqAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        int prevArrayBuf = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        int prevViewportX, prevViewportY, prevViewportW, prevViewportH;
        boolean[] prevColorMask = new boolean[4];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer viewport = stack.mallocInt(16); GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            prevViewportX = viewport.get(0); prevViewportY = viewport.get(1); prevViewportW = viewport.get(2); prevViewportH = viewport.get(3);
            ByteBuffer mask = stack.malloc(4); GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            for (int i = 0; i < 4; i++) prevColorMask[i] = mask.get(i) != 0;
        }

        int[] prevUnitTex = new int[7];
        int[] prevSamplers = new int[7];
        boolean samplersCaptured = false;
        boolean sceneActive = false;
        boolean sceneInPlace = false;
        boolean canBarrierGl45 = false;
        try {
            for (int u = 0; u < 7; u++) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + u);
                prevUnitTex[u] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                prevSamplers[u] = GlSamplerCompat.getBindingForActiveUnit();
            }
            samplersCaptured = true;

            float cine = nukeLightActive ? cinematics() : 0.0F;
            if (!DEBUG_REPLACE && !SOLID_ADD) {
                // When uvDistort is guaranteed zero (cinematics off), read main color in-place via
                // glTextureBarrier (GL 4.5 / ARB_texture_barrier) to avoid a full-screen texture copy.
                GLCapabilities caps = GL.getCapabilities();
                canBarrierGl45 = caps != null && caps.OpenGL45;
                boolean canBarrierArb = caps != null && caps.GL_ARB_texture_barrier;
                if ((cine <= 0.001F) && (canBarrierGl45 || canBarrierArb)) {
                    sceneActive = true;
                    sceneInPlace = true;
                } else if (sceneCopySupported) {
                    sceneActive = copySceneTexture(in.colorTexture(), in.width(), in.height(), prevUnitTex[0]);
                }
            }
            if (!ensureFbo(in.colorTexture(), in.width(), in.height())) {
                return;
            }

            // Unlock Iris state locks and assert physical GL state so cached wrappers cannot no-op.
            ShaderBindResync.forceIrisDepthColorEnabledQuiet();
            IrisReflectionBridge.blendModeUnlock();
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glDepthMask(false);
            GL11.glColorMask(true, true, true, true);
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.colorMask(true, true, true, true);

            // Bind nearest sampler on depth units 0/1 and unbind foreign sampler objects on 2..6
            // so single-level FBO attachments (cloud, dist, bloom, trace, scene) are never poisoned
            // by a leftover mipmapped or NEAREST sampler from Iris/vanilla/another mod.
            int sampler = GlSamplerCompat.nearestClampSampler();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(in.depthTexture());
            GlSamplerCompat.bind(0, sampler);

            if (in.dhTexture() > 0) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE1);
                GlStateManager._bindTexture(in.dhTexture());
                GlSamplerCompat.bind(1, sampler);
            }
            for (int u = 2; u < 7; u++) {
                GlSamplerCompat.bind(u, 0);
            }

            float vanillaFar = com.hbm_m.client.render.far.LongRangeSpace.vanillaFarPlane();
            boolean dhBlitted = dhBlittedThisFrame && !cleanDepthSnapshotValid;

            // Offscreen HDR NukeTorex cloud + Dual Kawase bloom (runs even if world lighting is off)
            boolean cloudReady = false;
            if (hasLiveCloud) {
                cloudReady = RawNukeCloudPass.render(
                        in.width(), in.height(),
                        hbmProj, projBuf, modelViewBuf, hbmMvInv,
                        camX, camY, camZ,
                        vanillaFar, frameVanillaReverseZ, frameClipZeroToOne,
                        dhBlitted,
                        in.dhTexture(), in.dhReverseZ(), in.dhZeroToOne(),
                        in.dhDepthRow(), in.dhFar(), in.dhFadeDist());
            }

            boolean traceReady = nukeLightActive && runHalfResTraceAndBlur(in, vanillaFar);
            if (!cloudReady && !lightActive) {
                return;
            }

            if (DEBUG_REPLACE || sceneActive) {
                GL11.glDisable(GL11.GL_BLEND);
                RenderSystem.disableBlend();
            } else {
                GL11.glEnable(GL11.GL_BLEND);
                GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
                GL20.glBlendEquation(GL20.GL_FUNC_ADD);
                RenderSystem.enableBlend();
                GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
                RenderSystem.blendEquation(GL20.GL_FUNC_ADD);
            }

            RenderSystem.viewport(0, 0, in.width(), in.height());
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);

            GlStateManager._glUseProgram(program);
            GL20.glUniform1i(uDepthTex0Loc, 0);
            GL20.glUniform1i(uDhDepthTexLoc, 1);
            GL20.glUniform1i(uSceneColorLoc, 2);
            GL20.glUniform1i(uVanillaReverseZLoc, frameVanillaReverseZ ? 1 : 0);

            int cloudColorTex = cloudReady ? RawNukeCloudPass.getColorTexture() : 0;
            int cloudDistTex = cloudReady ? RawNukeCloudPass.getDistTexture() : 0;
            int cloudBloomTex = cloudReady ? RawNukeCloudPass.getBloomTexture() : 0;
            GL20.glUniform1i(uCloudColorTexLoc, 3);
            GL20.glUniform1i(uCloudDistTexLoc, 5);
            GL20.glUniform1i(uHasCloudLayerLoc, (cloudColorTex > 0 && cloudDistTex > 0) ? 1 : 0);
            GL20.glUniform1i(uCloudBloomTexLoc, 6);
            GL20.glUniform1i(uHasCloudBloomLoc, cloudBloomTex > 0 ? 1 : 0);
            GL20.glUniform1i(uTraceTexLoc, 4);
            GL20.glUniform1i(uHasTraceTexLoc, traceReady ? 1 : 0);
            GL20.glUniform3f(uCamBlockModLoc, camBlockModX, camBlockModY, camBlockModZ);

            GL20.glUniformMatrix4fv(uProjLoc, false, projBuf);
            GL20.glUniformMatrix4fv(uProjInvLoc, false, projInvBuf);
            GL20.glUniformMatrix4fv(uModelViewLoc, false, modelViewBuf);
            GL20.glUniformMatrix4fv(uModelViewInvLoc, false, modelViewInvBuf);
            GL20.glUniform3f(uCamPosLoc, camX, camY, camZ);
            GL20.glUniform4fv(uSourcesLoc, NukeLightTracker.getSources());
            GL20.glUniform1i(uSourceCountLoc, NukeLightTracker.getSourceCount());
            GL20.glUniform1fv(uSrcRadiusLoc, NukeLightTracker.getSrcRadius());
            GL20.glUniform2fv(uSrcShockLoc, NukeLightTracker.getSrcShock());
            GL20.glUniform4fv(uSrcExtraLoc, NukeLightTracker.getSrcExtra());
            GL20.glUniform3fv(uSrcLightTintLoc, NukeLightTracker.getSrcLightTint());
            GL20.glUniform1f(uTimeLoc, NukeLightTracker.getTimeSeconds());
            int activeMissiles = missileLightActive ? NukeLightTracker.getMissileLightCount() : 0;
            if (uMissileLightCountLoc >= 0) {
                GL20.glUniform1i(uMissileLightCountLoc, activeMissiles);
                if (activeMissiles > 0) {
                    if (uMissileLightsLoc >= 0) GL20.glUniform4fv(uMissileLightsLoc, NukeLightTracker.getMissileLights());
                    if (uMissileColorsLoc >= 0) GL20.glUniform4fv(uMissileColorsLoc, NukeLightTracker.getMissileColors());
                }
            }

            GL20.glUniform1f(uVanillaFarLoc, vanillaFar);
            GL20.glUniform1f(uIntensityLoc, intensity());
            GL20.glUniform1f(uHaloStrengthLoc, haloStrength());
            GL20.glUniform1f(uHeatScaleLoc, NukeLightTracker.HEAT_SCALE);
            GL20.glUniform2f(uResolutionLoc, (float) in.width(), (float) in.height());
            GL20.glUniform1f(uNormalScaleLoc, NORMAL_SCALE);
            GL20.glUniform1i(uDebugReplaceLoc, DEBUG_REPLACE ? 1 : 0);
            GL20.glUniform1i(uSolidAddLoc, SOLID_ADD ? 1 : 0);
            GL20.glUniform1i(uHasSceneLoc, sceneActive ? 1 : 0);
            GL20.glUniform1i(uSceneInPlaceLoc, sceneInPlace ? 1 : 0);
            GL20.glUniform1f(uCineLoc, cine);
            GL20.glUniform1i(uLightEnabledLoc, lightActive ? 1 : 0);
            GL20.glUniform1i(uDustEnabledLoc, postBlastDustEnabled() ? 1 : 0);
            GL20.glUniform1i(uDhBlittedInDepth0Loc, dhBlitted ? 1 : 0);

            if (in.dhTexture() > 0) {
                GL20.glUniform1i(uDhPresentLoc, 1);
                GL20.glUniform1i(uDhReverseZLoc, in.dhReverseZ() ? 1 : 0);
                GL20.glUniform1i(uDhZeroToOneLoc, in.dhZeroToOne() ? 1 : 0);
                var row = in.dhDepthRow();
                GL20.glUniform4f(uDhDepthRowLoc, row.x(), row.y(), row.z(), row.w());
                GL20.glUniform1f(uDhFarLoc, in.dhFar());
                GL20.glUniform1f(uDhFadeDistLoc, in.dhFadeDist());
            } else {
                GL20.glUniform1i(uDhPresentLoc, 0);
                GL20.glUniform1i(uDhReverseZLoc, 0);
                GL20.glUniform1i(uDhZeroToOneLoc, 0);
                GL20.glUniform1f(uDhFarLoc, 4096.0F);
                GL20.glUniform1f(uDhFadeDistLoc, 0.0F);
            }

            if (sceneActive) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE2);
                GlStateManager._bindTexture(sceneInPlace ? in.colorTexture() : sceneTex);
            }
            if (cloudColorTex > 0 && cloudDistTex > 0) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE3);
                GlStateManager._bindTexture(cloudColorTex);
                GlStateManager._activeTexture(GL13.GL_TEXTURE5);
                GlStateManager._bindTexture(cloudDistTex);
            }
            if (traceReady) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE4);
                GlStateManager._bindTexture(traceTexA);
            }
            if (cloudBloomTex > 0) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE6);
                GlStateManager._bindTexture(cloudBloomTex);
            }

            if (sceneInPlace) {
                if (canBarrierGl45) {
                    GL45.glTextureBarrier();
                } else {
                    ARBTextureBarrier.glTextureBarrier();
                }
            }
            RawFullscreenQuad.render();
        } finally {
            if (samplersCaptured) {
                for (int u = 0; u < 7; u++) {
                    GlSamplerCompat.bind(u, prevSamplers[u]);
                    GlStateManager._activeTexture(GL13.GL_TEXTURE0 + u);
                    GlStateManager._bindTexture(prevUnitTex[u]);
                }
            }
            GlStateManager._activeTexture(prevActiveTex);

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevArrayBuf);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
            RenderSystem.viewport(prevViewportX, prevViewportY, prevViewportW, prevViewportH);
            RenderSystem.colorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);

            if (cullWasEnabled) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (depthTestWasEnabled) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (scissorWasEnabled) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (stencilWasEnabled) GL11.glEnable(GL11.GL_STENCIL_TEST); else GL11.glDisable(GL11.GL_STENCIL_TEST);
            RenderSystem.depthMask(prevDepthMask); RenderSystem.depthFunc(prevDepthFunc);
            // Reset BlendMode.lastApplied BEFORE restoring physical blend state so it cannot clobber prevBlend*.
            ShaderBindResync.resetBlendModeToOpaque();
            GlStateManager._blendFuncSeparate(prevBlendSrcRgb, prevBlendDstRgb, prevBlendSrcAlpha, prevBlendDstAlpha);
            GL14.glBlendFuncSeparate(prevBlendSrcRgb, prevBlendDstRgb, prevBlendSrcAlpha, prevBlendDstAlpha);
            GL20.glBlendEquationSeparate(prevBlendEqRgb, prevBlendEqAlpha);
            if (blendWasEnabled) {
                RenderSystem.enableBlend();
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                RenderSystem.disableBlend();
                GL11.glDisable(GL11.GL_BLEND);
            }

            GlVaoSafety.bindVertexArray(prevVao);
            GlStateManager._glUseProgram(prevProgram);
        }
    }

    private static boolean copySceneTexture(int srcColorTex, int w, int h, int prevTex0) {
        if (!sceneCopySupported || srcColorTex <= 0 || w <= 0 || h <= 0) return false;

        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, srcColorTex);
            int internalFmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (internalFmt <= 0) internalFmt = GL11.GL_RGBA8;

            if (sceneTex != -1 && (sceneTexW != w || sceneTexH != h || sceneTexInternalFormat != internalFmt)) {
                GL11.glDeleteTextures(sceneTex);
                sceneTex = -1;
            }
            if (sceneTex == -1) {
                sceneTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                sceneTexW = w;
                sceneTexH = h;
                sceneTexInternalFormat = internalFmt;
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
        }

        if (!GlShaderUtil.copyColorTexture2D(srcColorTex, sceneTex, w, h)) {
            sceneCopyFailures++;
            if (sceneCopyFailures >= MAX_COPY_FAILURES) {
                sceneCopySupported = false;
                MainRegistry.LOGGER.warn("RawScreenSpaceLight: scene texture copy failed {} times - disabling cinematics pass", sceneCopyFailures);
            }
            return false;
        }
        sceneCopyFailures = 0;
        return true;
    }

    private static boolean ensureFbo(int colorTexture, int width, int height) {
        if (fbo != -1 && !GL30.glIsFramebuffer(fbo)) {
            fbo = -1;
            fboAttachedColorTex = -1;
            fboAttachedW = -1;
            fboAttachedH = -1;
        }
        if (fbo == -1) {
            fbo = GL30.glGenFramebuffers();
            fboAttachedColorTex = -1;
            fboAttachedW = -1;
            fboAttachedH = -1;
        }
        if (fbo <= 0) {
            return false;
        }
        // Always re-attach colorTexture: when Minecraft resizes mainRenderTarget (or Iris reloads),
        // glDeleteTextures orphans the old attachment on an unbound FBO and glGenTextures often
        // reuses the exact same integer ID. glFramebufferTexture2D is a cheap state bind; only run
        // the pipeline-syncing glCheckFramebufferStatus when texture ID or dimensions change.
        boolean needsCheck = (fboAttachedColorTex != colorTexture || fboAttachedW != width || fboAttachedH != height);
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTexture, 0);
        if (needsCheck) {
            GL20.glDrawBuffers(FBO_DRAW_BUFFERS);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
                fboAttachedColorTex = -1;
                fboAttachedW = -1;
                fboAttachedH = -1;
                skipFrame("FBO incomplete: 0x" + Integer.toHexString(status));
                return false;
            }
            fboAttachedColorTex = colorTexture;
            fboAttachedW = width;
            fboAttachedH = height;
        }
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        return true;
    }

    private static boolean ensureProgram() {
        if (program != -1 && GL20.glIsProgram(program)) return true;
        program = -1;
        try {
            String fshSource = GlShaderUtil.loadResource(RawScreenSpaceLight.class, "/assets/hbm_m/shaders/core/screen_space_light.fsh");
            int prog = GlShaderUtil.createRasterProgram(
                    RawFullscreenQuad.VERTEX_SHADER_SOURCE,
                    fshSource,
                    java.util.Map.of(0, "Position"),
                    "RawScreenSpaceLight");
            if (prog == 0) {
                return false;
            }
            program = prog;
            resolveUniformLocations();
            return true;
        } catch (Throwable t) {
            MainRegistry.LOGGER.error("RawScreenSpaceLight: shader compilation error:", t);
            return false;
        }
    }

    private static void resolveUniformLocations() {
        uDepthTex0Loc = GL20.glGetUniformLocation(program, "uDepthTex0");
        uDhDepthTexLoc = GL20.glGetUniformLocation(program, "uDhDepthTex");
        uVanillaReverseZLoc = GL20.glGetUniformLocation(program, "uVanillaReverseZ");
        uDhReverseZLoc = GL20.glGetUniformLocation(program, "uDhReverseZ");
        uDhZeroToOneLoc = GL20.glGetUniformLocation(program, "uDhZeroToOne");
        uDhPresentLoc = GL20.glGetUniformLocation(program, "uDhPresent");
        uDhDepthRowLoc = GL20.glGetUniformLocation(program, "uDhDepthRow");
        uDhFarLoc = GL20.glGetUniformLocation(program, "uDhFar");
        uDhFadeDistLoc = GL20.glGetUniformLocation(program, "uDhFadeDist");
        uProjLoc = GL20.glGetUniformLocation(program, "uProj");
        uProjInvLoc = GL20.glGetUniformLocation(program, "uProjInv");
        uModelViewLoc = GL20.glGetUniformLocation(program, "uModelView");
        uModelViewInvLoc = GL20.glGetUniformLocation(program, "uModelViewInv");
        uCamPosLoc = GL20.glGetUniformLocation(program, "uCamPos");
        uSourcesLoc = GL20.glGetUniformLocation(program, "uSources[0]");
        uSourceCountLoc = GL20.glGetUniformLocation(program, "uSourceCount");
        uSrcRadiusLoc = GL20.glGetUniformLocation(program, "uSrcRadius[0]");
        uSrcShockLoc = GL20.glGetUniformLocation(program, "uSrcShock[0]");
        uSrcExtraLoc = GL20.glGetUniformLocation(program, "uSrcExtra[0]");
        uSrcLightTintLoc = GL20.glGetUniformLocation(program, "uSrcLightTint[0]");
        uTimeLoc = GL20.glGetUniformLocation(program, "uTime");
        uMissileLightsLoc = GL20.glGetUniformLocation(program, "uMissileLights[0]");
        uMissileColorsLoc = GL20.glGetUniformLocation(program, "uMissileColors[0]");
        uMissileLightCountLoc = GL20.glGetUniformLocation(program, "uMissileLightCount");
        uVanillaFarLoc = GL20.glGetUniformLocation(program, "uVanillaFar");
        uIntensityLoc = GL20.glGetUniformLocation(program, "uIntensity");
        uHaloStrengthLoc = GL20.glGetUniformLocation(program, "uHaloStrength");
        uHeatScaleLoc = GL20.glGetUniformLocation(program, "uHeatScale");
        uResolutionLoc = GL20.glGetUniformLocation(program, "uResolution");
        uNormalScaleLoc = GL20.glGetUniformLocation(program, "uNormalScale");
        uDebugReplaceLoc = GL20.glGetUniformLocation(program, "uDebugReplace");
        uSolidAddLoc = GL20.glGetUniformLocation(program, "uSolidAdd");
        uSceneColorLoc = GL20.glGetUniformLocation(program, "uSceneColor");
        uHasSceneLoc = GL20.glGetUniformLocation(program, "uHasScene");
        uSceneInPlaceLoc = GL20.glGetUniformLocation(program, "uSceneInPlace");
        uCineLoc = GL20.glGetUniformLocation(program, "uCine");
        uLightEnabledLoc = GL20.glGetUniformLocation(program, "uLightEnabled");
        uDustEnabledLoc = GL20.glGetUniformLocation(program, "uDustEnabled");
        uDhBlittedInDepth0Loc = GL20.glGetUniformLocation(program, "uDhBlittedInDepth0");
        uCloudColorTexLoc = GL20.glGetUniformLocation(program, "uCloudColorTex");
        uCloudDistTexLoc = GL20.glGetUniformLocation(program, "uCloudDistTex");
        uHasCloudLayerLoc = GL20.glGetUniformLocation(program, "uHasCloudLayer");
        uCloudBloomTexLoc = GL20.glGetUniformLocation(program, "uCloudBloomTex");
        uHasCloudBloomLoc = GL20.glGetUniformLocation(program, "uHasCloudBloom");
        uTraceTexLoc = GL20.glGetUniformLocation(program, "uTraceTex");
        uHasTraceTexLoc = GL20.glGetUniformLocation(program, "uHasTraceTex");
        uCamBlockModLoc = GL20.glGetUniformLocation(program, "uCamBlockMod");
    }

    private static boolean runHalfResTraceAndBlur(Inputs in, float vanillaFar) {
        if (!traceSupported || intensity() <= 0.001F || NukeLightTracker.getSourceCount() <= 0) {
            return false;
        }
        int halfW = Math.max(1, in.width() >> 1);
        int halfH = Math.max(1, in.height() >> 1);
        if (!ensureTracePrograms() || !ensureTraceTargets(halfW, halfH)) {
            return false;
        }

        GL11.glDisable(GL11.GL_BLEND);
        RenderSystem.disableBlend();
        RenderSystem.viewport(0, 0, halfW, halfH);

        // Pass 1: Half-res shadow + godray raymarch into traceFboA
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, traceFboA);
        GlStateManager._glUseProgram(traceProgram);
        GL20.glUniform1i(tDepthTex0Loc, 0);
        GL20.glUniform1i(tDhDepthTexLoc, 1);
        GL20.glUniform1i(tVanillaReverseZLoc, frameVanillaReverseZ ? 1 : 0);
        GL20.glUniformMatrix4fv(tProjLoc, false, projBuf);
        GL20.glUniformMatrix4fv(tProjInvLoc, false, projInvBuf);
        GL20.glUniformMatrix4fv(tModelViewLoc, false, modelViewBuf);
        GL20.glUniformMatrix4fv(tModelViewInvLoc, false, modelViewInvBuf);
        GL20.glUniform3f(tCamPosLoc, camX, camY, camZ);
        GL20.glUniform4fv(tSourcesLoc, NukeLightTracker.getSources());
        GL20.glUniform1i(tSourceCountLoc, NukeLightTracker.getSourceCount());
        GL20.glUniform1fv(tSrcRadiusLoc, NukeLightTracker.getSrcRadius());
        GL20.glUniform1f(tVanillaFarLoc, vanillaFar);
        GL20.glUniform1f(tHeatScaleLoc, NukeLightTracker.HEAT_SCALE);
        GL20.glUniform1i(tDhBlittedInDepth0Loc, (dhBlittedThisFrame && !cleanDepthSnapshotValid) ? 1 : 0);
        GL20.glUniform2f(tResolutionLoc, (float) in.width(), (float) in.height());
        if (in.dhTexture() > 0) {
            GL20.glUniform1i(tDhPresentLoc, 1);
            GL20.glUniform1i(tDhReverseZLoc, in.dhReverseZ() ? 1 : 0);
            GL20.glUniform1i(tDhZeroToOneLoc, in.dhZeroToOne() ? 1 : 0);
            var row = in.dhDepthRow();
            GL20.glUniform4f(tDhDepthRowLoc, row.x(), row.y(), row.z(), row.w());
            GL20.glUniform1f(tDhFarLoc, in.dhFar());
            GL20.glUniform1f(tDhFadeDistLoc, in.dhFadeDist());
        } else {
            GL20.glUniform1i(tDhPresentLoc, 0);
            GL20.glUniform1i(tDhReverseZLoc, 0);
            GL20.glUniform1i(tDhZeroToOneLoc, 0);
            GL20.glUniform1f(tDhFarLoc, 4096.0F);
            GL20.glUniform1f(tDhFadeDistLoc, 0.0F);
        }
        RawFullscreenQuad.render();

        // Pass 2A: Horizontal 7-tap depth-aware bilateral blur (traceTexA -> traceFboB)
        GlStateManager._glUseProgram(blurProgram);
        GL20.glUniform1i(bInputTexLoc, 4);
        GlStateManager._activeTexture(GL13.GL_TEXTURE4);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, traceFboB);
        GlStateManager._bindTexture(traceTexA);
        GL20.glUniform2f(bDirectionLoc, 1.0F / (float) halfW, 0.0F);
        RawFullscreenQuad.render();

        // Pass 2B: Vertical 7-tap depth-aware bilateral blur (traceTexB -> traceFboA)
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, traceFboA);
        GlStateManager._bindTexture(traceTexB);
        GL20.glUniform2f(bDirectionLoc, 0.0F, 1.0F / (float) halfH);
        RawFullscreenQuad.render();

        return true;
    }

    private static boolean ensureTracePrograms() {
        if (traceProgram != -1 && !GL20.glIsProgram(traceProgram)) traceProgram = -1;
        if (blurProgram != -1 && !GL20.glIsProgram(blurProgram)) blurProgram = -1;
        if (traceProgram != -1 && blurProgram != -1) {
            return true;
        }
        try {
            if (traceProgram == -1) {
                String fsh = GlShaderUtil.loadResource(RawScreenSpaceLight.class, "/assets/hbm_m/shaders/core/screen_space_light_trace.fsh");
                int p = GlShaderUtil.createRasterProgram(RawFullscreenQuad.VERTEX_SHADER_SOURCE, fsh, java.util.Map.of(0, "Position"), "RawScreenSpaceLightTrace");
                if (p == 0) {
                    traceSupported = false;
                    return false;
                }
                traceProgram = p;
                tDepthTex0Loc = GL20.glGetUniformLocation(traceProgram, "uDepthTex0");
                tDhDepthTexLoc = GL20.glGetUniformLocation(traceProgram, "uDhDepthTex");
                tVanillaReverseZLoc = GL20.glGetUniformLocation(traceProgram, "uVanillaReverseZ");
                tDhReverseZLoc = GL20.glGetUniformLocation(traceProgram, "uDhReverseZ");
                tDhZeroToOneLoc = GL20.glGetUniformLocation(traceProgram, "uDhZeroToOne");
                tDhPresentLoc = GL20.glGetUniformLocation(traceProgram, "uDhPresent");
                tDhDepthRowLoc = GL20.glGetUniformLocation(traceProgram, "uDhDepthRow");
                tDhFarLoc = GL20.glGetUniformLocation(traceProgram, "uDhFar");
                tDhFadeDistLoc = GL20.glGetUniformLocation(traceProgram, "uDhFadeDist");
                tProjLoc = GL20.glGetUniformLocation(traceProgram, "uProj");
                tProjInvLoc = GL20.glGetUniformLocation(traceProgram, "uProjInv");
                tModelViewLoc = GL20.glGetUniformLocation(traceProgram, "uModelView");
                tModelViewInvLoc = GL20.glGetUniformLocation(traceProgram, "uModelViewInv");
                tCamPosLoc = GL20.glGetUniformLocation(traceProgram, "uCamPos");
                tSourcesLoc = GL20.glGetUniformLocation(traceProgram, "uSources[0]");
                tSourceCountLoc = GL20.glGetUniformLocation(traceProgram, "uSourceCount");
                tSrcRadiusLoc = GL20.glGetUniformLocation(traceProgram, "uSrcRadius[0]");
                tVanillaFarLoc = GL20.glGetUniformLocation(traceProgram, "uVanillaFar");
                tHeatScaleLoc = GL20.glGetUniformLocation(traceProgram, "uHeatScale");
                tDhBlittedInDepth0Loc = GL20.glGetUniformLocation(traceProgram, "uDhBlittedInDepth0");
                tResolutionLoc = GL20.glGetUniformLocation(traceProgram, "uResolution");
            }
            if (blurProgram == -1) {
                String fsh = GlShaderUtil.loadResource(RawScreenSpaceLight.class, "/assets/hbm_m/shaders/core/screen_space_light_blur.fsh");
                int p = GlShaderUtil.createRasterProgram(RawFullscreenQuad.VERTEX_SHADER_SOURCE, fsh, java.util.Map.of(0, "Position"), "RawScreenSpaceLightBlur");
                if (p == 0) {
                    traceSupported = false;
                    return false;
                }
                blurProgram = p;
                bInputTexLoc = GL20.glGetUniformLocation(blurProgram, "uInputTex");
                bDirectionLoc = GL20.glGetUniformLocation(blurProgram, "uDirection");
            }
            return true;
        } catch (Throwable t) {
            traceSupported = false;
            MainRegistry.LOGGER.warn("RawScreenSpaceLight: half-res trace/blur shaders unavailable, falling back to full-res:", t);
            return false;
        }
    }

    private static boolean ensureTraceTargets(int w, int h) {
        if (traceFboA != -1 && traceFboB != -1
                && GL30.glIsFramebuffer(traceFboA) && GL30.glIsFramebuffer(traceFboB)
                && traceTexA != -1 && traceTexB != -1 && traceW == w && traceH == h) {
            return true;
        }
        destroyTraceTargets();
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE4);
        int prevTex4 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            traceTexA = createHalfResRgba16f(w, h);
            traceTexB = createHalfResRgba16f(w, h);
            traceFboA = createSingleColorFbo(traceTexA);
            traceFboB = createSingleColorFbo(traceTexB);
            if (traceFboA <= 0 || traceFboB <= 0) {
                destroyTraceTargets();
                traceSupported = false;
                MainRegistry.LOGGER.warn("RawScreenSpaceLight: half-res RGBA16F FBO incomplete, falling back to full-res");
                return false;
            }
            traceW = w;
            traceH = h;
            return true;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex4);
            GlStateManager._activeTexture(prevActive);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        }
    }

    private static int createHalfResRgba16f(int w, int h) {
        int tex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL30.GL_HALF_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return tex;
    }

    private static int createSingleColorFbo(int colorTex) {
        int id = GL30.glGenFramebuffers();
        if (id <= 0) return -1;
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, id);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTex, 0);
        GL20.glDrawBuffers(FBO_DRAW_BUFFERS);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            GL30.glDeleteFramebuffers(id);
            return -1;
        }
        return id;
    }

    private static void destroyTraceTargets() {
        if (traceFboA != -1) { GL30.glDeleteFramebuffers(traceFboA); traceFboA = -1; }
        if (traceFboB != -1) { GL30.glDeleteFramebuffers(traceFboB); traceFboB = -1; }
        if (traceTexA != -1) { GL11.glDeleteTextures(traceTexA); traceTexA = -1; }
        if (traceTexB != -1) { GL11.glDeleteTextures(traceTexB); traceTexB = -1; }
        traceW = -1;
        traceH = -1;
    }

    public static void destroy() {
        GlSamplerCompat.destroy();
        if (program != -1) {
            GL20.glDeleteProgram(program);
            program = -1;
        }
        if (traceProgram != -1) {
            GL20.glDeleteProgram(traceProgram);
            traceProgram = -1;
        }
        if (blurProgram != -1) {
            GL20.glDeleteProgram(blurProgram);
            blurProgram = -1;
        }
        destroyTraceTargets();
        traceSupported = true;
        if (fbo != -1) {
            GL30.glDeleteFramebuffers(fbo);
            fbo = -1;
        }
        fboAttachedColorTex = -1;
        fboAttachedW = -1;
        fboAttachedH = -1;
        if (sceneTex != -1) {
            GL11.glDeleteTextures(sceneTex);
            sceneTex = -1;
            sceneTexW = -1;
            sceneTexH = -1;
            sceneTexInternalFormat = -1;
        }
        if (cleanDepthTex != -1) {
            GL11.glDeleteTextures(cleanDepthTex);
            cleanDepthTex = -1;
            cleanDepthW = -1;
            cleanDepthH = -1;
            cleanDepthInternalFormat = -1;
        }
        cleanDepthSnapshotValid = false;
        dhBlittedThisFrame = false;
        vanillaMatricesValid = false;
        sceneCopySupported = true;
        sceneCopyFailures = 0;
        depthCopySupported = true;
        depthCopyFailures = 0;
        latched = false;
        consecutiveFailures = 0;
        loggedFirstDraw = false;
        lastDrawnRenderFrame = -1L;
        notedOnce.clear();
        NukeLightTracker.reset();
    }
}


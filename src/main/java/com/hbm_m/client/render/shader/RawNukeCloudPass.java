package com.hbm_m.client.render.shader;

import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.particle.nt.NukeTorex;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4fc;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Map;

/**
 * Post-composite offscreen HDR renderer for {@link NukeTorex} mushroom clouds and
 * detonation flashes, paired with a 3-mip Dual Kawase HDR bloom chain.
 *
 * <p>Uses pure OpenGL 3.2 Core ({@code #version 150}, raw VAO/VBO/IBO, zero compute
 * shaders, zero GL 4.0 per-buffer blend calls, zero Minecraft {@code VertexBuffer} or
 * {@code ShaderInstance} dependencies) so it works identically across 1.20.1 Forge,
 * 1.21.1 NeoForge, and 26.3 NeoForge (both vanilla and Iris/Oculus shaderpacks).</p>
 *
 * <p>MRT layout under global {@code GL_ONE, GL_ONE_MINUS_SRC_ALPHA} blending:
 * <ul>
 *   <li>Attachment 0 ({@code RGBA16F}): premultiplied linear HDR color {@code rgb * a}
 *       and accumulated opacity {@code a}. Additive flash writes {@code a = 0.0}.</li>
 *   <li>Attachment 1 ({@code R32F}): premultiplied weighted linear clip-W distance
 *       {@code fragDist * a} (shader writes {@code a} into {@code outDist.a} so
 *       {@code GL_ONE_MINUS_SRC_ALPHA} matches attachment 0 exactly).</li>
 * </ul></p>
 */
public final class RawNukeCloudPass {

    private RawNukeCloudPass() {}

    /** Floats per vertex: pos(3) + uv(2) + color(4) + meta(3) = 12 floats (48 bytes). */
    public static final int FLOATS_PER_VERT = 12;
    public static final int FLOATS_PER_QUAD = FLOATS_PER_VERT * 4;

    private static final boolean FULL_RES = Boolean.getBoolean("hbm.nukeCloud.fullRes");
    private static final boolean FORCE_LEGACY = Boolean.getBoolean("hbm.nukeCloud.legacy");
    private static final int MAX_CONSECUTIVE_FAILURES = 60;
    private static final int BLOOM_MIPS = 3;
    private static final int[] MRT_DRAW_BUFFERS = {GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1};
    private static final int[] SINGLE_DRAW_BUFFER = {GL30.GL_COLOR_ATTACHMENT0};

    private static volatile boolean latched = false;
    private static int consecutiveFailures = 0;
    private static boolean loggedFirstDraw = false;

    // Cloud MRT program & uniforms
    private static int cloudProgram = -1;
    private static int uProjLoc = -1, uModelViewLoc = -1, uClipZeroToOneLoc = -1;
    private static int uTexLoc = -1, uDepthTex0Loc = -1, uDhDepthTexLoc = -1;
    private static int uVanillaReverseZLoc = -1, uDhReverseZLoc = -1, uDhZeroToOneLoc = -1;
    private static int uDhPresentLoc = -1, uDhDepthRowLoc = -1, uDhFarLoc = -1, uDhFadeDistLoc = -1;
    private static int uVanillaFarLoc = -1, uDhBlittedInDepth0Loc = -1, uProjInvLoc = -1;
    private static int uTargetSizeLoc = -1, uCamPosLoc = -1;
    private static int uCamRightLoc = -1, uCamUpLoc = -1, uCamForwardLoc = -1;
    private static int uSunDirLoc = -1, uDayFactorLoc = -1;
    private static int uSourcesLoc = -1, uSrcExtraLoc = -1, uSrcCoreTintLoc = -1;
    private static int uSourceCountLoc = -1, uHeatScaleLoc = -1;

    // Dual Kawase bloom program & uniforms
    private static int bloomProgram = -1;
    private static int bInputTexLoc = -1, bTexelSizeLoc = -1, bModeLoc = -1;
    private static boolean bloomSupported = true;

    // Geometry buffers (VAO + dynamic VBO + shared quad IBO)
    private static int vao = -1, vbo = -1, ibo = -1, iboQuadCapacity = 0;

    // Offscreen MRT FBO (RGBA16F color + R32F distance)
    private static int cloudFbo = -1;
    private static int cloudColorTex = -1, cloudDistTex = -1;
    private static int cloudW = -1, cloudH = -1;

    // 3-mip Dual Kawase bloom FBOs & textures
    private static final int[] bloomFbo = {-1, -1, -1};
    private static final int[] bloomTex = {-1, -1, -1};
    private static final int[] bloomW = {-1, -1, -1};
    private static final int[] bloomH = {-1, -1, -1};

    // Per-frame outputs
    private static boolean validThisFrame = false;
    private static boolean bloomValidThisFrame = false;

    // Reusable CPU staging buffers (zero per-frame heap churn once warmed)
    private static final QuadSink CLOUD_SINK = new QuadSink(4096);
    private static final QuadSink FLASH_SINK = new QuadSink(256);
    private static ByteBuffer uploadBuf = ByteBuffer.allocateDirect(4096 * FLOATS_PER_QUAD * 4)
            .order(ByteOrder.nativeOrder());
    private static final FloatBuffer projInvBuf = ByteBuffer.allocateDirect(64)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private static final Matrix4f projInvScratch = new Matrix4f();
    private static final Vector3f camRightScratch = new Vector3f();
    private static final Vector3f camLeftScratch = new Vector3f();
    private static final Vector3f camUpScratch = new Vector3f();
    private static final Vector3f camForwardScratch = new Vector3f();

    /**
     * Growable primitive float array for zero-allocation quad emission from {@link NukeTorex}.
     */
    public static final class QuadSink {
        private float[] data;
        private int floatCount;

        QuadSink(int initialQuads) {
            this.data = new float[initialQuads * FLOATS_PER_QUAD];
        }

        public void reset() {
            this.floatCount = 0;
        }

        public int quadCount() {
            return this.floatCount / FLOATS_PER_QUAD;
        }

        public int floatCount() {
            return this.floatCount;
        }

        public float[] data() {
            return this.data;
        }

        public void ensureAdditionalQuads(int quads) {
            int needed = this.floatCount + quads * FLOATS_PER_QUAD;
            if (needed > this.data.length) {
                int next = Math.max(needed, this.data.length * 2);
                this.data = java.util.Arrays.copyOf(this.data, next);
            }
        }

        /**
         * Appends one camera-facing billboard quad matching {@code ImmediateVertexWriter.billboardQuad}
         * corner order so {@code vUv = (0,0)} is top-left and {@code (1,1)} is bottom-right.
         */
        public void putBillboard(float cx, float cy, float cz,
                                 float lx, float ly, float lz,
                                 float ux, float uy, float uz,
                                 float r, float g, float b, float a,
                                 float puffRadius, float puffHeat, float mode) {
            int idx = this.floatCount;
            if (idx + FLOATS_PER_QUAD > this.data.length) {
                this.data = java.util.Arrays.copyOf(this.data, Math.max(idx + FLOATS_PER_QUAD, this.data.length * 2));
            }
            float[] d = this.data;
            // Corner 0: -left - up -> UV (1, 1) (bottom-right)
            d[idx++] = cx - lx - ux; d[idx++] = cy - ly - uy; d[idx++] = cz - lz - uz;
            d[idx++] = 1.0F;         d[idx++] = 1.0F;
            d[idx++] = r;            d[idx++] = g;            d[idx++] = b;            d[idx++] = a;
            d[idx++] = puffRadius;   d[idx++] = puffHeat;     d[idx++] = mode;

            // Corner 1: -left + up -> UV (1, 0) (top-right)
            d[idx++] = cx - lx + ux; d[idx++] = cy - ly + uy; d[idx++] = cz - lz + uz;
            d[idx++] = 1.0F;         d[idx++] = 0.0F;
            d[idx++] = r;            d[idx++] = g;            d[idx++] = b;            d[idx++] = a;
            d[idx++] = puffRadius;   d[idx++] = puffHeat;     d[idx++] = mode;

            // Corner 2: +left + up -> UV (0, 0) (top-left)
            d[idx++] = cx + lx + ux; d[idx++] = cy + ly + uy; d[idx++] = cz + lz + uz;
            d[idx++] = 0.0F;         d[idx++] = 0.0F;
            d[idx++] = r;            d[idx++] = g;            d[idx++] = b;            d[idx++] = a;
            d[idx++] = puffRadius;   d[idx++] = puffHeat;     d[idx++] = mode;

            // Corner 3: +left - up -> UV (0, 1) (bottom-left)
            d[idx++] = cx + lx - ux; d[idx++] = cy + ly - uy; d[idx++] = cz + lz - uz;
            d[idx++] = 0.0F;         d[idx++] = 1.0F;
            d[idx++] = r;            d[idx++] = g;            d[idx++] = b;            d[idx++] = a;
            d[idx++] = puffRadius;   d[idx++] = puffHeat;     d[idx++] = mode;

            this.floatCount = idx;
        }
    }

    /**
     * True when offscreen HDR rendering owns {@link NukeTorex} (so {@link ParticleEngineNT}
     * skips drawing {@code NukeTorex} into {@code LongRangePipeline} / {@code NtDirectPass}).
     * Automatically falls back to legacy rendering if this pass is disabled or latched.
     */
    public static boolean isActive() {
        if (FORCE_LEGACY || latched || RawScreenSpaceLight.isLatched()) {
            return false;
        }
        //? if >=26.1 {
        /*if (!com.hbm_m.platform.legacy.client.LegacyRenderSystem.isOpenGl()) {
            return false;
        }
        *///?}
        // Legacy Oculus 1.6.13 uses net.coderbot.iris.pipeline.newshader.NewWorldRenderingPipeline,
        // which MixinIrisRenderingPipelinePreComposite does not target; fall back cleanly to legacy NukeTorex.
        if (ShaderCompatibilityDetector.isExternalShaderActive()) {
            Object pipeline = IrisReflectionBridge.getLivePipeline();
            if (pipeline == null || !"net.irisshaders.iris.pipeline.IrisRenderingPipeline".equals(pipeline.getClass().getName())) {
                return false;
            }
        }
        return true;
    }

    public static void resetFrame() {
        validThisFrame = false;
        bloomValidThisFrame = false;
    }

    public static boolean hasValidOutput() {
        return validThisFrame && cloudColorTex > 0 && cloudDistTex > 0;
    }

    public static int getColorTexture() {
        return validThisFrame ? cloudColorTex : 0;
    }

    public static int getDistTexture() {
        return validThisFrame ? cloudDistTex : 0;
    }

    public static int getBloomTexture() {
        return (validThisFrame && bloomValidThisFrame && bloomTex[0] > 0) ? bloomTex[0] : 0;
    }

    /**
     * Renders all live {@link NukeTorex} cloudlets and flashes into the offscreen MRT FBO
     * and runs the 3-mip Dual Kawase HDR bloom chain.
     *
     * <p>Expects depth units 0 ({@code uDepthTex0}) and 1 ({@code uDhDepthTex}) to already be
     * bound with nearest samplers by {@link RawScreenSpaceLight}.</p>
     */
    public static boolean render(int fullW, int fullH,
                                 Matrix4f proj, FloatBuffer projBuf,
                                 FloatBuffer mvBuf, Matrix4f mvInv,
                                 float camX, float camY, float camZ,
                                 float vanillaFar, boolean vanillaReverseZ, boolean clipZeroToOne,
                                 boolean dhBlittedInDepth0,
                                 int dhTex, boolean dhReverseZ, boolean dhZeroToOne,
                                 Vector4fc dhDepthRow, float dhFar, float dhFadeDist) {
        validThisFrame = false;
        bloomValidThisFrame = false;
        if (!isActive() || fullW <= 0 || fullH <= 0) {
            return false;
        }

        // Extract camera basis directly from mvInv so billboard quads & spherical normals align bit-for-bit
        camRightScratch.set(mvInv.m00(), mvInv.m01(), mvInv.m02());
        if (camRightScratch.lengthSquared() > 1e-8F) camRightScratch.normalize(); else camRightScratch.set(1.0F, 0.0F, 0.0F);
        camUpScratch.set(mvInv.m10(), mvInv.m11(), mvInv.m12());
        if (camUpScratch.lengthSquared() > 1e-8F) camUpScratch.normalize(); else camUpScratch.set(0.0F, 1.0F, 0.0F);
        camForwardScratch.set(-mvInv.m20(), -mvInv.m21(), -mvInv.m22());
        if (camForwardScratch.lengthSquared() > 1e-8F) camForwardScratch.normalize(); else camForwardScratch.set(0.0F, 0.0F, -1.0F);
        camLeftScratch.set(-camRightScratch.x, -camRightScratch.y, -camRightScratch.z);

        CLOUD_SINK.reset();
        FLASH_SINK.reset();
        float partialTick = NukeLightTracker.getLastPartialTick();
        ParticleEngineNT.INSTANCE.collectOffscreenNukeQuads(
                CLOUD_SINK, FLASH_SINK,
                camX, camY, camZ,
                camLeftScratch, camUpScratch, camForwardScratch,
                partialTick);

        int cloudQuads = CLOUD_SINK.quadCount();
        int flashQuads = FLASH_SINK.quadCount();
        if (cloudQuads == 0 && flashQuads == 0) {
            return false;
        }

        int cloudTexId = cloudQuads > 0 ? resolveTexture(NukeTorex.getCloudletTexture()) : -1;
        int flashTexId = flashQuads > 0 ? resolveTexture(NukeTorex.getFlashTexture()) : -1;
        if ((cloudQuads > 0 && cloudTexId <= 0) && (flashQuads > 0 && flashTexId <= 0)) {
            return false;
        }

        int targetW = FULL_RES ? fullW : Math.max(1, fullW >> 1);
        int targetH = FULL_RES ? fullH : Math.max(1, fullH >> 1);

        float prevClearR = 0.0F, prevClearG = 0.0F, prevClearB = 0.0F, prevClearA = 0.0F;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer cc = stack.mallocFloat(4);
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, cc);
            prevClearR = cc.get(0); prevClearG = cc.get(1); prevClearB = cc.get(2); prevClearA = cc.get(3);
        }

        try {
            if (!ensureCloudProgram() || !ensureVao() || !ensureCloudTarget(targetW, targetH)) {
                recordFailure("program/vao/fbo setup failed");
                return false;
            }

            int maxQuads = Math.max(cloudQuads, flashQuads);
            ensureQuadIndices(maxQuads);

            projInvScratch.set(proj).invert();
            projInvBuf.clear();
            projInvScratch.get(projInvBuf);
            projInvBuf.limit(16).position(0);

            // Sun direction & day factor (matches RawThermalVision, Stonecutter-safe on 26.3)
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            float timeOfDay = level != null ? (level.getDayTime() % 24000L) : 6000.0F;
            float sunAngle = (timeOfDay / 24000.0F) * (float) (Math.PI * 2.0);
            float sunX = Mth.cos(sunAngle);
            float sunY = Mth.sin(sunAngle);
            float dayFactor = Mth.clamp((sunY + 0.15F) * 2.5F, 0.0F, 1.0F);
            float sunLen = (float) Math.sqrt(sunX * sunX + Math.max(0.05F, sunY) * Math.max(0.05F, sunY) + 0.25F * 0.25F);
            float sunDirX = sunX / sunLen;
            float sunDirY = Math.max(0.05F, sunY) / sunLen;
            float sunDirZ = 0.25F / sunLen;

            // Bind MRT FBO and clear both attachments (RGBA16F color + R32F distance) to 0
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, cloudFbo);
            GL20.glDrawBuffers(MRT_DRAW_BUFFERS);
            RenderSystem.viewport(0, 0, targetW, targetH);
            GL11.glColorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);

            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            // Premultiplied back-to-front blending across BOTH MRT attachments (GL 3.0 core).
            // Smoke writes outColor=(rgb*a, a) and outDist=(dist*a, 0, 0, a).
            // Flash writes outColor=(flash*a, 0) and outDist=(0, 0, 0, 0) -> pure additive!
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL20.glBlendEquation(GL20.GL_FUNC_ADD);
            RenderSystem.enableBlend();
            GlStateManager._blendFuncSeparate(
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            RenderSystem.blendEquation(GL20.GL_FUNC_ADD);

            GlStateManager._glUseProgram(cloudProgram);
            GL20.glUniformMatrix4fv(uProjLoc, false, projBuf);
            GL20.glUniformMatrix4fv(uModelViewLoc, false, mvBuf);
            GL20.glUniform1i(uClipZeroToOneLoc, clipZeroToOne ? 1 : 0);
            GL20.glUniform1i(uTexLoc, 2);
            GL20.glUniform1i(uDepthTex0Loc, 0);
            GL20.glUniform1i(uDhDepthTexLoc, 1);
            GL20.glUniform1i(uVanillaReverseZLoc, vanillaReverseZ ? 1 : 0);
            GL20.glUniform1f(uVanillaFarLoc, vanillaFar);
            GL20.glUniform1i(uDhBlittedInDepth0Loc, dhBlittedInDepth0 ? 1 : 0);
            GL20.glUniformMatrix4fv(uProjInvLoc, false, projInvBuf);
            GL20.glUniform2f(uTargetSizeLoc, (float) targetW, (float) targetH);
            GL20.glUniform3f(uCamPosLoc, camX, camY, camZ);
            GL20.glUniform3f(uCamRightLoc, camRightScratch.x, camRightScratch.y, camRightScratch.z);
            GL20.glUniform3f(uCamUpLoc, camUpScratch.x, camUpScratch.y, camUpScratch.z);
            GL20.glUniform3f(uCamForwardLoc, camForwardScratch.x, camForwardScratch.y, camForwardScratch.z);
            GL20.glUniform3f(uSunDirLoc, sunDirX, sunDirY, sunDirZ);
            GL20.glUniform1f(uDayFactorLoc, dayFactor);
            GL20.glUniform4fv(uSourcesLoc, NukeLightTracker.getSources());
            GL20.glUniform4fv(uSrcExtraLoc, NukeLightTracker.getSrcExtra());
            GL20.glUniform3fv(uSrcCoreTintLoc, NukeLightTracker.getSrcCoreTint());
            GL20.glUniform1i(uSourceCountLoc, NukeLightTracker.getSourceCount());
            GL20.glUniform1f(uHeatScaleLoc, NukeLightTracker.HEAT_SCALE);

            if (dhTex > 0) {
                GL20.glUniform1i(uDhPresentLoc, 1);
                GL20.glUniform1i(uDhReverseZLoc, dhReverseZ ? 1 : 0);
                GL20.glUniform1i(uDhZeroToOneLoc, dhZeroToOne ? 1 : 0);
                GL20.glUniform4f(uDhDepthRowLoc, dhDepthRow.x(), dhDepthRow.y(), dhDepthRow.z(), dhDepthRow.w());
                GL20.glUniform1f(uDhFarLoc, dhFar);
                GL20.glUniform1f(uDhFadeDistLoc, dhFadeDist);
            } else {
                GL20.glUniform1i(uDhPresentLoc, 0);
                GL20.glUniform1i(uDhReverseZLoc, 0);
                GL20.glUniform1i(uDhZeroToOneLoc, 0);
                GL20.glUniform1f(uDhFarLoc, 4096.0F);
                GL20.glUniform1f(uDhFadeDistLoc, 0.0F);
            }

            GlVaoSafety.bindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);

            if (cloudQuads > 0 && cloudTexId > 0) {
                GlStateManager._bindTexture(cloudTexId);
                uploadAndDrawQuads(CLOUD_SINK);
            }
            if (flashQuads > 0 && flashTexId > 0) {
                GlStateManager._bindTexture(flashTexId);
                uploadAndDrawQuads(FLASH_SINK);
            }

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            validThisFrame = true;
            consecutiveFailures = 0;

            if (!loggedFirstDraw) {
                loggedFirstDraw = true;
                MainRegistry.LOGGER.info(
                        "RawNukeCloudPass: FIRST DRAW {}x{} (fullRes={}): cloudQuads={} flashQuads={} dhPresent={}",
                        targetW, targetH, FULL_RES, cloudQuads, flashQuads, dhTex > 0);
            }

            // 3-mip Dual Kawase HDR bloom over >1.0 core & flash excess
            if (bloomSupported && ensureBloomProgram() && ensureBloomTargets(targetW, targetH)) {
                runDualKawaseBloom(targetW, targetH);
                bloomValidThisFrame = true;
            }
            return true;
        } catch (Throwable t) {
            recordFailure(t.toString());
            return false;
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL11.glClearColor(prevClearR, prevClearG, prevClearB, prevClearA);
        }
    }

    private static void uploadAndDrawQuads(QuadSink sink) {
        int floats = sink.floatCount();
        int quads = sink.quadCount();
        if (floats <= 0 || quads <= 0) {
            return;
        }
        int bytes = floats * 4;
        if (uploadBuf.capacity() < bytes) {
            uploadBuf = ByteBuffer.allocateDirect(Math.max(bytes * 2, 65536)).order(ByteOrder.nativeOrder());
        }
        uploadBuf.clear();
        uploadBuf.asFloatBuffer().put(sink.data(), 0, floats);
        ((java.nio.Buffer) uploadBuf).limit(bytes);
        // Orphan previous VBO storage before upload to avoid implicit GPU sync stalls on older drivers.
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, bytes, GL15.GL_STREAM_DRAW);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, uploadBuf);
        GL11.glDrawElements(GL11.GL_TRIANGLES, quads * 6, GL11.GL_UNSIGNED_INT, 0L);
    }

    private static void runDualKawaseBloom(int srcW, int srcH) {
        GlStateManager._glUseProgram(bloomProgram);
        GL20.glUniform1i(bInputTexLoc, 6);
        GlStateManager._activeTexture(GL13.GL_TEXTURE6);

        // Downsample chain (blending off): cloudColorTex -> mip0 -> mip1 -> mip2
        GL11.glDisable(GL11.GL_BLEND);
        RenderSystem.disableBlend();

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, bloomFbo[0]);
        RenderSystem.viewport(0, 0, bloomW[0], bloomH[0]);
        GlStateManager._bindTexture(cloudColorTex);
        GL20.glUniform2f(bTexelSizeLoc, 1.0F / (float) srcW, 1.0F / (float) srcH);
        GL20.glUniform1i(bModeLoc, 0);
        RawFullscreenQuad.render();

        for (int i = 1; i < BLOOM_MIPS; i++) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, bloomFbo[i]);
            RenderSystem.viewport(0, 0, bloomW[i], bloomH[i]);
            GlStateManager._bindTexture(bloomTex[i - 1]);
            GL20.glUniform2f(bTexelSizeLoc, 1.0F / (float) bloomW[i - 1], 1.0F / (float) bloomH[i - 1]);
            GL20.glUniform1i(bModeLoc, 1);
            RawFullscreenQuad.render();
        }

        // Upsample chain (additive GL_ONE, GL_ONE): mip2 -> mip1 -> mip0
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        GL20.glBlendEquation(GL20.GL_FUNC_ADD);
        RenderSystem.enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        RenderSystem.blendEquation(GL20.GL_FUNC_ADD);
        GL20.glUniform1i(bModeLoc, 2);

        for (int i = BLOOM_MIPS - 1; i >= 1; i--) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, bloomFbo[i - 1]);
            RenderSystem.viewport(0, 0, bloomW[i - 1], bloomH[i - 1]);
            GlStateManager._bindTexture(bloomTex[i]);
            GL20.glUniform2f(bTexelSizeLoc, 1.0F / (float) bloomW[i], 1.0F / (float) bloomH[i]);
            RawFullscreenQuad.render();
        }
    }

    private static int resolveTexture(ResourceLocation loc) {
        if (loc == null) return -1;
        try {
            var tm = Minecraft.getInstance().getTextureManager();
            var tex = tm.getTexture(loc);
            if (tex == null) {
                int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
                GlStateManager._activeTexture(GL13.GL_TEXTURE2);
                int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                try {
                    tm.bindForSetup(loc);
                    tex = tm.getTexture(loc);
                } finally {
                    GlStateManager._bindTexture(prevTex);
                    GlStateManager._activeTexture(prevActive);
                }
            }
            return tex == null ? -1 : tex.getId();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void recordFailure(String reason) {
        consecutiveFailures++;
        if (consecutiveFailures == 1 || consecutiveFailures % 10 == 0) {
            MainRegistry.LOGGER.warn("RawNukeCloudPass: frame failed (attempt {}): {}", consecutiveFailures, reason);
        }
        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES && !latched) {
            latched = true;
            MainRegistry.LOGGER.warn("RawNukeCloudPass: {} consecutive failures - permanently disabled, falling back to legacy NukeTorex rendering", consecutiveFailures);
        }
    }

    private static boolean ensureCloudProgram() {
        if (cloudProgram != -1 && GL20.glIsProgram(cloudProgram)) {
            return true;
        }
        try {
            String vsh = GlShaderUtil.loadResource(RawNukeCloudPass.class, "/assets/hbm_m/shaders/core/nuke_cloud_offscreen.vsh");
            String fsh = GlShaderUtil.loadResource(RawNukeCloudPass.class, "/assets/hbm_m/shaders/core/nuke_cloud_offscreen.fsh");
            int prog = GlShaderUtil.createRasterProgram(
                    vsh,
                    fsh,
                    Map.of(0, "aPos", 1, "aUv", 2, "aColor", 3, "aMeta"),
                    Map.of(0, "outColor", 1, "outDist"),
                    "RawNukeCloudPass");
            if (prog == 0) {
                return false;
            }
            cloudProgram = prog;
            uProjLoc = GL20.glGetUniformLocation(prog, "uProj");
            uModelViewLoc = GL20.glGetUniformLocation(prog, "uModelView");
            uClipZeroToOneLoc = GL20.glGetUniformLocation(prog, "uClipZeroToOne");
            uTexLoc = GL20.glGetUniformLocation(prog, "uTex");
            uDepthTex0Loc = GL20.glGetUniformLocation(prog, "uDepthTex0");
            uDhDepthTexLoc = GL20.glGetUniformLocation(prog, "uDhDepthTex");
            uVanillaReverseZLoc = GL20.glGetUniformLocation(prog, "uVanillaReverseZ");
            uDhReverseZLoc = GL20.glGetUniformLocation(prog, "uDhReverseZ");
            uDhZeroToOneLoc = GL20.glGetUniformLocation(prog, "uDhZeroToOne");
            uDhPresentLoc = GL20.glGetUniformLocation(prog, "uDhPresent");
            uDhDepthRowLoc = GL20.glGetUniformLocation(prog, "uDhDepthRow");
            uDhFarLoc = GL20.glGetUniformLocation(prog, "uDhFar");
            uDhFadeDistLoc = GL20.glGetUniformLocation(prog, "uDhFadeDist");
            uVanillaFarLoc = GL20.glGetUniformLocation(prog, "uVanillaFar");
            uDhBlittedInDepth0Loc = GL20.glGetUniformLocation(prog, "uDhBlittedInDepth0");
            uProjInvLoc = GL20.glGetUniformLocation(prog, "uProjInv");
            uTargetSizeLoc = GL20.glGetUniformLocation(prog, "uTargetSize");
            uCamPosLoc = GL20.glGetUniformLocation(prog, "uCamPos");
            uCamRightLoc = GL20.glGetUniformLocation(prog, "uCamRight");
            uCamUpLoc = GL20.glGetUniformLocation(prog, "uCamUp");
            uCamForwardLoc = GL20.glGetUniformLocation(prog, "uCamForward");
            uSunDirLoc = GL20.glGetUniformLocation(prog, "uSunDir");
            uDayFactorLoc = GL20.glGetUniformLocation(prog, "uDayFactor");
            uSourcesLoc = GL20.glGetUniformLocation(prog, "uSources[0]");
            uSrcExtraLoc = GL20.glGetUniformLocation(prog, "uSrcExtra[0]");
            uSrcCoreTintLoc = GL20.glGetUniformLocation(prog, "uSrcCoreTint[0]");
            uSourceCountLoc = GL20.glGetUniformLocation(prog, "uSourceCount");
            uHeatScaleLoc = GL20.glGetUniformLocation(prog, "uHeatScale");
            return true;
        } catch (Throwable t) {
            MainRegistry.LOGGER.warn("RawNukeCloudPass: cloud shader init error:", t);
            return false;
        }
    }

    private static boolean ensureBloomProgram() {
        if (!bloomSupported) return false;
        if (bloomProgram != -1 && GL20.glIsProgram(bloomProgram)) return true;
        try {
            String fsh = GlShaderUtil.loadResource(RawNukeCloudPass.class, "/assets/hbm_m/shaders/core/nuke_cloud_bloom.fsh");
            int prog = GlShaderUtil.createRasterProgram(
                    RawFullscreenQuad.VERTEX_SHADER_SOURCE,
                    fsh,
                    Map.of(0, "Position"),
                    "RawNukeCloudBloom");
            if (prog == 0) {
                bloomSupported = false;
                return false;
            }
            bloomProgram = prog;
            bInputTexLoc = GL20.glGetUniformLocation(prog, "uInputTex");
            bTexelSizeLoc = GL20.glGetUniformLocation(prog, "uTexelSize");
            bModeLoc = GL20.glGetUniformLocation(prog, "uMode");
            return true;
        } catch (Throwable t) {
            bloomSupported = false;
            MainRegistry.LOGGER.warn("RawNukeCloudPass: bloom shader unavailable, disabling cloud bloom:", t);
            return false;
        }
    }

    private static boolean ensureVao() {
        if (vao != -1 && GL30.glIsVertexArray(vao)) {
            return true;
        }
        if (vbo != -1 && GL15.glIsBuffer(vbo)) GL15.glDeleteBuffers(vbo);
        if (ibo != -1 && GL15.glIsBuffer(ibo)) GL15.glDeleteBuffers(ibo);
        vbo = GL15.glGenBuffers();
        ibo = GL15.glGenBuffers();
        vao = GL30.glGenVertexArrays();
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevArrayBuf = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            GlVaoSafety.bindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            int stride = FLOATS_PER_VERT * 4;
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, stride, 12L);
            GL20.glEnableVertexAttribArray(2);
            GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, stride, 20L);
            GL20.glEnableVertexAttribArray(3);
            GL20.glVertexAttribPointer(3, 3, GL11.GL_FLOAT, false, stride, 36L);
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ibo);
            iboQuadCapacity = 0;
        } finally {
            GlVaoSafety.bindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevArrayBuf);
        }
        return true;
    }

    private static void ensureQuadIndices(int quads) {
        if (quads <= iboQuadCapacity) {
            return;
        }
        int newCap = Math.max(quads, Math.max(256, iboQuadCapacity * 2));
        IntBuffer indices = ByteBuffer.allocateDirect(newCap * 6 * 4)
                .order(ByteOrder.nativeOrder()).asIntBuffer();
        for (int q = 0; q < newCap; q++) {
            int v = q * 4;
            indices.put(v).put(v + 1).put(v + 2).put(v + 2).put(v + 3).put(v);
        }
        indices.flip();
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        try {
            GlVaoSafety.bindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ibo);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STATIC_DRAW);
            iboQuadCapacity = newCap;
        } finally {
            GlVaoSafety.bindVertexArray(prevVao);
        }
    }

    private static boolean ensureCloudTarget(int w, int h) {
        if (cloudFbo != -1 && GL30.glIsFramebuffer(cloudFbo)
                && cloudColorTex != -1 && cloudDistTex != -1
                && cloudW == w && cloudH == h) {
            return true;
        }
        destroyCloudTarget();
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE3);
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            cloudFbo = GL30.glGenFramebuffers();
            if (cloudFbo <= 0) {
                cloudFbo = -1;
                return false;
            }
            cloudColorTex = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, cloudColorTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL30.GL_HALF_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            cloudDistTex = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, cloudDistTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, w, h, 0, GL11.GL_RED, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, cloudFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, cloudColorTex, 0);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GL11.GL_TEXTURE_2D, cloudDistTex, 0);
            GL20.glDrawBuffers(MRT_DRAW_BUFFERS);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                MainRegistry.LOGGER.warn("RawNukeCloudPass: MRT FBO incomplete (0x{})", Integer.toHexString(status));
                destroyCloudTarget();
                return false;
            }
            cloudW = w;
            cloudH = h;
            return true;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
            GlStateManager._activeTexture(prevActive);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        }
    }

    private static boolean ensureBloomTargets(int srcW, int srcH) {
        int w0 = Math.max(1, srcW >> 1);
        int h0 = Math.max(1, srcH >> 1);
        if (bloomFbo[0] != -1 && GL30.glIsFramebuffer(bloomFbo[0])
                && bloomTex[0] != -1 && bloomW[0] == w0 && bloomH[0] == h0) {
            return true;
        }
        destroyBloomTargets();
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE6);
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            int cw = w0, ch = h0;
            for (int i = 0; i < BLOOM_MIPS; i++) {
                int tex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, cw, ch, 0, GL11.GL_RGBA, GL30.GL_HALF_FLOAT, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

                int fb = GL30.glGenFramebuffers();
                if (fb <= 0) {
                    GL11.glDeleteTextures(tex);
                    destroyBloomTargets();
                    bloomSupported = false;
                    return false;
                }
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fb);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
                GL20.glDrawBuffers(SINGLE_DRAW_BUFFER);
                if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    GL30.glDeleteFramebuffers(fb);
                    GL11.glDeleteTextures(tex);
                    destroyBloomTargets();
                    bloomSupported = false;
                    return false;
                }
                bloomTex[i] = tex;
                bloomFbo[i] = fb;
                bloomW[i] = cw;
                bloomH[i] = ch;
                cw = Math.max(1, cw >> 1);
                ch = Math.max(1, ch >> 1);
            }
            return true;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
            GlStateManager._activeTexture(prevActive);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        }
    }

    private static void destroyCloudTarget() {
        if (cloudFbo != -1) { GL30.glDeleteFramebuffers(cloudFbo); cloudFbo = -1; }
        if (cloudColorTex != -1) { GL11.glDeleteTextures(cloudColorTex); cloudColorTex = -1; }
        if (cloudDistTex != -1) { GL11.glDeleteTextures(cloudDistTex); cloudDistTex = -1; }
        cloudW = -1;
        cloudH = -1;
    }

    private static void destroyBloomTargets() {
        for (int i = 0; i < BLOOM_MIPS; i++) {
            if (bloomFbo[i] != -1) { GL30.glDeleteFramebuffers(bloomFbo[i]); bloomFbo[i] = -1; }
            if (bloomTex[i] != -1) { GL11.glDeleteTextures(bloomTex[i]); bloomTex[i] = -1; }
            bloomW[i] = -1;
            bloomH[i] = -1;
        }
    }

    public static void destroy() {
        if (cloudProgram != -1) { GL20.glDeleteProgram(cloudProgram); cloudProgram = -1; }
        if (bloomProgram != -1) { GL20.glDeleteProgram(bloomProgram); bloomProgram = -1; }
        if (vao != -1) { GL30.glDeleteVertexArrays(vao); vao = -1; }
        if (vbo != -1) { GL15.glDeleteBuffers(vbo); vbo = -1; }
        if (ibo != -1) { GL15.glDeleteBuffers(ibo); ibo = -1; iboQuadCapacity = 0; }
        destroyCloudTarget();
        destroyBloomTargets();
        bloomSupported = true;
        validThisFrame = false;
        bloomValidThisFrame = false;
        latched = false;
        consecutiveFailures = 0;
        loggedFirstDraw = false;
    }
}

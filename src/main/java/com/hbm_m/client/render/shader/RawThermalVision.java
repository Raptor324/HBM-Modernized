package com.hbm_m.client.render.shader;

import com.hbm_m.client.model.nmesh.NMeshData;
import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.client.render.debug.NucleusFrameCapture;
import com.hbm_m.compat.sbw.SbwCompat;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.powerarmor.overlay.HbmThermalHandler;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Two-pass LWIR White-Hot microbolometer thermal vision renderer.
 * Pass 1: Renders LivingEntity geometry into a depth-tested thermal mask texture
 *         against mainRenderTarget's depth buffer (works with Iris/Oculus & Nucleus).
 * Pass 2: Runs the LWIR post-process (DDE dark halos, AGC, temporal ghosting,
 *         solar/normal terrain heat, rain washout, FPN + NUC shutter calibration).
 */
public final class RawThermalVision {
    private RawThermalVision() {}

    private static final int FLOATS_PER_VERTEX = 10; // x, y, z, nx, ny, nz, u, v, heat, relY
    private static final double MAX_ENTITY_DIST_SQ = 128.0 * 128.0;
    private static final int[] FBO_DRAW_BUFFERS = {GL30.GL_COLOR_ATTACHMENT0};
    private static final int MAX_CONSECUTIVE_FAILURES = 30;
    private static final float NUC_INTERVAL_SECONDS = 55.0F;
    private static final float NUC_FREEZE_SECONDS = 0.24F;

    private record DrawBatch(RenderType type, int startVertex, int count) {}

    private static float[] vertexData = new float[4096 * FLOATS_PER_VERTEX];
    private static int vertexCount = 0;
    private static final java.util.List<DrawBatch> drawBatches = new java.util.ArrayList<>(128);
    private static FloatBuffer uploadBuf = ByteBuffer.allocateDirect(4096 * FLOATS_PER_VERTEX * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();

    private static int entityProgram = -1, postProgram = -1;
    private static int maskFbo = -1, maskDepthRbo = -1, postFbo = -1, entityVao = -1, entityVbo = -1;
    private static int entityVboCapacityFloats = 0;
    private static int thermalMaskTex = -1, maskW = -1, maskH = -1;
    private static int sceneTex = -1, sceneW = -1, sceneH = -1, sceneFmt = -1, lastSrcColorTex = -1;
    private static int prevThermalTex = -1, prevW = -1, prevH = -1, prevFmt = -1;
    private static final IdentityHashMap<RenderType, Integer> RENDER_TYPE_TEX_CACHE = new IdentityHashMap<>(64);

    private static int uEntProjLoc = -1, uEntMvLoc = -1, uEntTexLoc = -1, uEntHasTexLoc = -1;
    private static int uDepthTex0Loc = -1, uSceneColorLoc = -1, uThermalMaskLoc = -1, uPrevThermalLoc = -1;
    private static int uProjLoc = -1, uModelViewInvLoc = -1, uCamPosLoc = -1, uResolutionLoc = -1, uVanillaFarLoc = -1;
    private static int uSunDirLoc = -1, uDayFactorLoc = -1, uCrossoverLoc = -1, uRainLevelLoc = -1;
    private static int uTimeLoc = -1, uFpnDriftLoc = -1, uNucFreezeLoc = -1, uAgcExposureLoc = -1;

    private static volatile boolean latched = false;
    private static boolean loggedFirstDraw = false;
    private static boolean loggedFirstNonZeroVerts = false;
    private static boolean loggedCollectError = false;
    private static int consecutiveFailures = 0;
    private static long lastDrawnRenderFrame = -1L;

    private static final FloatBuffer projBuf = directFloats(16);
    private static final FloatBuffer modelViewBuf = directFloats(16);
    private static final FloatBuffer modelViewInvBuf = directFloats(16);
    private static final Matrix4f hbmProj = new Matrix4f(), hbmMv = new Matrix4f(), hbmMvInv = new Matrix4f();
    private static final Matrix4f vanillaCapturedProj = new Matrix4f(), vanillaCapturedMv = new Matrix4f();
    private static volatile boolean headSnapshotValid = false;
    private static volatile boolean vanillaMatricesValid = false;
    private static float camX, camY, camZ;

    private static long lastNanos = 0L;
    private static float elapsedTime = 0.0F;
    private static float fpnDrift = 0.0F;
    private static float nucFreezeTimer = 0.0F;
    private static float agcExposure = 1.15F;

    private static final EntityCollector ENTITY_COLLECTOR = new EntityCollector();
    private static boolean collectingEntities = false;

    public static boolean isCollectingEntities() {
        return collectingEntities;
    }

    public static void emitSubMeshes(PoseStack pose, ResourceLocation texture, java.util.List<NMeshData.SubMesh> subMeshes) {
        if (!collectingEntities || subMeshes == null || subMeshes.isEmpty() || texture == null) return;
        ENTITY_COLLECTOR.resetQuad();
        RenderType type = ENTITY_COLLECTOR.getOrReuseSolidType(texture);
        if (ENTITY_COLLECTOR.activeBatchType != type) {
            if (ENTITY_COLLECTOR.activeBatchType != null && vertexCount > ENTITY_COLLECTOR.activeBatchStart) {
                drawBatches.add(new DrawBatch(ENTITY_COLLECTOR.activeBatchType, ENTITY_COLLECTOR.activeBatchStart,
                        vertexCount - ENTITY_COLLECTOR.activeBatchStart));
            }
            ENTITY_COLLECTOR.activeBatchType = type;
            ENTITY_COLLECTOR.activeBatchStart = vertexCount;
        }
        Matrix4f mat = pose.last().pose();
        Matrix3f nmat = pose.last().normal();
        float m00 = mat.m00(), m01 = mat.m01(), m02 = mat.m02();
        float m10 = mat.m10(), m11 = mat.m11(), m12 = mat.m12();
        float m20 = mat.m20(), m21 = mat.m21(), m22 = mat.m22();
        float m30 = mat.m30(), m31 = mat.m31(), m32 = mat.m32();
        float n00 = nmat.m00(), n01 = nmat.m01(), n02 = nmat.m02();
        float n10 = nmat.m10(), n11 = nmat.m11(), n12 = nmat.m12();
        float n20 = nmat.m20(), n21 = nmat.m21(), n22 = nmat.m22();
        float heat = ENTITY_COLLECTOR.currentBaseHeat;
        float minY = ENTITY_COLLECTOR.entityMinY;
        float height = ENTITY_COLLECTOR.entityHeight;
        for (int s = 0; s < subMeshes.size(); s++) {
            NMeshData.SubMesh sm = subMeshes.get(s);
            int ic = sm.indexCount();
            for (int t = 0; t + 2 < ic; t += 3) {
                for (int k = 0; k < 3; k++) {
                    int vi = sm.index(t + k);
                    float px = sm.posX(vi), py = sm.posY(vi), pz = sm.posZ(vi);
                    float tx = m00 * px + m10 * py + m20 * pz + m30;
                    float ty = m01 * px + m11 * py + m21 * pz + m31;
                    float tz = m02 * px + m12 * py + m22 * pz + m32;
                    float nx = sm.normX(vi), ny = sm.normY(vi), nz = sm.normZ(vi);
                    float tnx = n00 * nx + n10 * ny + n20 * nz;
                    float tny = n01 * nx + n11 * ny + n21 * nz;
                    float tnz = n02 * nx + n12 * ny + n22 * nz;
                    pushVertex(tx, ty, tz, tnx, tny, tnz, sm.u(vi), 1.0F - sm.v(vi), heat, (ty - minY) / height);
                }
            }
        }
    }

    private static FloatBuffer directFloats(int floats) {
        return ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static void setMat(FloatBuffer buf, Matrix4f mat) {
        buf.clear();
        mat.get(buf);
        buf.limit(16).position(0);
    }

    public static void captureFrameMatrices() {
        headSnapshotValid = false;
        if (latched) return;
        try {
            Matrix4fc proj = IrisReflectionBridge.getGbufferProjection();
            Matrix4fc mv = IrisReflectionBridge.getGbufferModelView();
            if (proj == null || mv == null) return;
            storeFrameMatrices(proj, mv);
            headSnapshotValid = true;
        } catch (Throwable ignored) {}
    }

    public static void captureVanillaFrameMatrices(Matrix4fc proj, Matrix4fc mv) {
        if (latched || proj == null || mv == null) return;
        vanillaCapturedProj.set(proj);
        vanillaCapturedMv.set(mv);
        vanillaMatricesValid = true;
        if (!ShaderCompatibilityDetector.isExternalShaderActive()) {
            storeFrameMatrices(vanillaCapturedProj, vanillaCapturedMv);
            headSnapshotValid = true;
        }
    }

    private static void storeFrameMatrices(Matrix4fc proj, Matrix4fc mv) {
        hbmProj.set(proj); setMat(projBuf, hbmProj);
        hbmMv.set(mv); setMat(modelViewBuf, hbmMv);
        hbmMvInv.set(mv).invert(); setMat(modelViewInvBuf, hbmMvInv);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        camX = (float) cam.x;
        camY = (float) cam.y;
        camZ = (float) cam.z;
    }

    private static boolean fillFrameMatrices() throws Throwable {
        if (headSnapshotValid) return true;
        if (ShaderCompatibilityDetector.isExternalShaderActive()) {
            Matrix4fc proj = IrisReflectionBridge.getGbufferProjection();
            Matrix4fc mv = IrisReflectionBridge.getGbufferModelView();
            if (proj != null && mv != null) {
                storeFrameMatrices(proj, mv);
                return true;
            }
        }
        if (vanillaMatricesValid) {
            storeFrameMatrices(vanillaCapturedProj, vanillaCapturedMv);
            return true;
        }
        Matrix4f rsProj = RenderSystem.getProjectionMatrix();
        Matrix4f basisMv = com.hbm_m.client.render.FrameViewState.viewBasisRotation();
        if (rsProj != null && basisMv != null) {
            storeFrameMatrices(rsProj, basisMv);
            return true;
        }
        return false;
    }

    public static void collectEntities(float partialTick) {
        vertexCount = 0;
        drawBatches.clear();
        ENTITY_COLLECTOR.activeBatchType = null;
        ENTITY_COLLECTOR.activeBatchStart = 0;
        ENTITY_COLLECTOR.lastSolidTex = null;
        ENTITY_COLLECTOR.lastSolidType = null;
        if (latched || nucFreezeTimer > 0.0F || !HbmThermalHandler.isThermalShaderModeActive()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        var camera = mc.gameRenderer.getMainCamera();
        Vec3 cameraPos = camera.getPosition();
        var lookF = camera.getLookVector();
        Vec3 camLook = new Vec3(lookF.x(), lookF.y(), lookF.z());
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        boolean oldShadow = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);
        mc.getEntityRenderDispatcher().setRenderShadow(false);

        double effectiveMaxDist = Math.min(128.0, Math.max(48.0,
                mc.options.getEffectiveRenderDistance() * 16.0 * mc.options.entityDistanceScaling().get()));
        double effectiveMaxDistSq = Math.min(MAX_ENTITY_DIST_SQ, effectiveMaxDist * effectiveMaxDist);

        PoseStack poseStack = new PoseStack();
        collectingEntities = true;
        try {
            for (Entity entity : mc.level.entitiesForRendering()) {
                boolean isLiving = entity instanceof LivingEntity;
                boolean isVehicle = !isLiving && SbwCompat.isVehicle(entity);
                if (!isLiving && !isVehicle) continue;
                if (entity == mc.player && firstPerson) continue;
                if (isVehicle && entity == mc.player.getVehicle() && firstPerson) continue;
                double distSq = entity.distanceToSqr(cameraPos);
                if (distSq > effectiveMaxDistSq) continue;
                if (!isVehicle && !entity.shouldRender(cameraPos.x, cameraPos.y, cameraPos.z)) continue;

                double lerpX = Mth.lerp(partialTick, entity.xo, entity.getX());
                double lerpY = Mth.lerp(partialTick, entity.yo, entity.getY());
                double lerpZ = Mth.lerp(partialTick, entity.zo, entity.getZ());

                double rx = lerpX - cameraPos.x;
                double ry = lerpY - cameraPos.y;
                double rz = lerpZ - cameraPos.z;
                if (distSq > 64.0) {
                    double invLen = 1.0 / Math.sqrt(rx * rx + ry * ry + rz * rz);
                    double dot = (rx * camLook.x + ry * camLook.y + rz * camLook.z) * invLen;
                    if (dot < 0.0) continue;
                } else if (distSq > 36.0) {
                    double invLen = 1.0 / Math.sqrt(rx * rx + ry * ry + rz * rz);
                    double dot = (rx * camLook.x + ry * camLook.y + rz * camLook.z) * invLen;
                    if (dot < -0.25) continue;
                }

                ENTITY_COLLECTOR.currentBaseHeat = isLiving
                        ? getEntityBaseHeat((LivingEntity) entity)
                        : getVehicleBaseHeat(entity);
                ENTITY_COLLECTOR.entityMinY = (float) ry;
                ENTITY_COLLECTOR.entityHeight = Math.max(0.2F, entity.getBbHeight());

                try {
                    mc.getEntityRenderDispatcher().render(
                            entity,
                            rx,
                            ry,
                            rz,
                            entity.getViewYRot(partialTick),
                            partialTick,
                            poseStack,
                            ENTITY_COLLECTOR,
                            15728880
                    );
                } catch (Throwable perEntityErr) {
                    if (!loggedCollectError) {
                        loggedCollectError = true;
                        MainRegistry.LOGGER.warn("RawThermalVision: entity render error on {}", entity.getType(), perEntityErr);
                    }
                } finally {
                    ENTITY_COLLECTOR.resetQuad();
                }
            }
        } finally {
            collectingEntities = false;
            ENTITY_COLLECTOR.finishAllBatches();
            mc.options.entityShadows().set(oldShadow);
            mc.getEntityRenderDispatcher().setRenderShadow(oldShadow);
        }
    }

    private static float getVehicleBaseHeat(Entity entity) {
        if (entity.isOnFire()) {
            return 1.35F;
        }
        if (!entity.getPassengers().isEmpty() || entity.getDeltaMovement().lengthSqr() > 1.0E-4D) {
            return 1.15F;
        }
        return 0.95F;
    }

    private static float getEntityBaseHeat(LivingEntity entity) {
        if (entity.isOnFire() || entity instanceof Blaze || entity instanceof MagmaCube || entity instanceof Strider) {
            return 1.35F;
        }
        if (entity instanceof Skeleton || entity instanceof Stray || entity instanceof WitherSkeleton
                || entity instanceof IronGolem || entity instanceof SnowGolem) {
            return 0.80F;
        }
        if (entity instanceof Animal) {
            return 0.95F;
        }
        return 1.10F;
    }

    public static void drawIfReady() {
        if (latched || !HbmThermalHandler.isThermalShaderModeActive()) {
            lastNanos = 0L;
            return;
        }
        long currentRenderFrame = com.hbm_m.client.render.IrisShadowBatchCollector.renderFrame();
        if (currentRenderFrame > 0 && lastDrawnRenderFrame == currentRenderFrame) {
            return;
        }
        try {
            var main = Minecraft.getInstance().getMainRenderTarget();
            if (main == null) return;
            int color = main.getColorTextureId();
            int depth = main.getDepthTextureId();
            int width = main.width;
            int height = main.height;
            if (color <= 0 || depth <= 0 || width <= 0 || height <= 0) return;

            if (!ensurePrograms() || !RawFullscreenQuad.ensureQuad()) {
                latched = true;
                return;
            }
            if (!fillFrameMatrices()) return;

            updateDynamicState();
            NucleusFrameCapture.recordEvent("LIGHT_PASS_THERMAL_PRE", null, null);
            draw(color, depth, width, height);
            NucleusFrameCapture.recordEvent("LIGHT_PASS_THERMAL_POST", null, null);
            lastDrawnRenderFrame = currentRenderFrame;
            consecutiveFailures = 0;
        } catch (Throwable t) {
            consecutiveFailures++;
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                latched = true;
                MainRegistry.LOGGER.warn("RawThermalVision: permanently disabled after {} failures:", consecutiveFailures, t);
            }
        } finally {
            headSnapshotValid = false;
            vanillaMatricesValid = false;
        }
    }

    private static void updateDynamicState() {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016F : Math.min(0.1F, Math.max(0.001F, (now - lastNanos) * 1.0e-9F));
        lastNanos = now;
        elapsedTime += dt;

        if (nucFreezeTimer > 0.0F) {
            nucFreezeTimer = Math.max(0.0F, nucFreezeTimer - dt);
        } else {
            fpnDrift += dt / NUC_INTERVAL_SECONDS;
            if (fpnDrift >= 1.0F) {
                fpnDrift = 0.0F;
                nucFreezeTimer = NUC_FREEZE_SECONDS;
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) {
                    mc.player.playSound(SoundEvents.LEVER_CLICK, 0.15F, 1.9F);
                }
            }
        }

        Minecraft mc = Minecraft.getInstance();
        float targetAgc = 1.18F;
        if (NukeLightTracker.getSourceCount() > 0) {
            targetAgc = 0.72F; // Bright nuke flash compresses background gain
        } else if (mc.level != null) {
            float rain = mc.level.getRainLevel(1.0F);
            targetAgc = Mth.lerp(rain, 1.18F, 1.04F);
        }
        float alpha = 1.0F - (float) Math.exp(-dt * 2.5F);
        agcExposure = Mth.lerp(alpha, agcExposure, targetAgc);
    }

    private static void draw(int colorTex, int depthTex, int width, int height) {
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthTestWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean stencilWasEnabled = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        boolean blendWasEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        int prevBlendSrcRgb = GL11.glGetInteger(GL20.GL_BLEND_SRC_RGB);
        int prevBlendDstRgb = GL11.glGetInteger(GL20.GL_BLEND_DST_RGB);
        int prevBlendSrcAlpha = GL11.glGetInteger(GL20.GL_BLEND_SRC_ALPHA);
        int prevBlendDstAlpha = GL11.glGetInteger(GL20.GL_BLEND_DST_ALPHA);
        int prevBlendEquation = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
        int prevBlendEqAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        double prevClearDepth = GL11.glGetDouble(GL11.GL_DEPTH_CLEAR_VALUE);

        int prevViewportX, prevViewportY, prevViewportW, prevViewportH;
        boolean[] prevColorMask = new boolean[4];
        float[] prevClearColor = new float[4];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer viewport = stack.mallocInt(16);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            prevViewportX = viewport.get(0);
            prevViewportY = viewport.get(1);
            prevViewportW = viewport.get(2);
            prevViewportH = viewport.get(3);
            ByteBuffer mask = stack.malloc(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            for (int i = 0; i < 4; i++) prevColorMask[i] = mask.get(i) != 0;
            FloatBuffer cc = stack.mallocFloat(4);
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, cc);
            for (int i = 0; i < 4; i++) prevClearColor[i] = cc.get(i);
        }

        int[] prevUnitTex = new int[4];
        int[] prevSamplers = new int[4];
        for (int u = 0; u < 4; u++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + u);
            prevUnitTex[u] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            prevSamplers[u] = GlSamplerCompat.getBindingForActiveUnit();
        }

        if (!ensureTextures(colorTex, width, height) || !ensureMaskFbo(width, height) || !ensurePostFbo(colorTex)) {
            for (int u = 0; u < 4; u++) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + u);
                GlStateManager._bindTexture(prevUnitTex[u]);
            }
            GlStateManager._activeTexture(prevActiveTex);
            return;
        }

        try {
            ShaderBindResync.forceIrisDepthColorEnabledQuiet();
            IrisReflectionBridge.blendModeUnlock();
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            // Resolve any uncached RenderType -> texId BEFORE setting Pass 1 FBO/GL state,
            // avoiding per-batch setupRenderState/clearRenderState thrash inside the draw loop.
            if (vertexCount > 0 && nucFreezeTimer <= 0.0F) {
                if (RENDER_TYPE_TEX_CACHE.size() > 1024) {
                    RENDER_TYPE_TEX_CACHE.clear();
                }
                for (int i = 0; i < drawBatches.size(); i++) {
                    DrawBatch batch = drawBatches.get(i);
                    if (batch.count() <= 0) continue;
                    RenderType rt = batch.type();
                    if (!RENDER_TYPE_TEX_CACHE.containsKey(rt)) {
                        int texId = 0;
                        try {
                            rt.setupRenderState();
                            texId = RenderSystem.getShaderTexture(0);
                        } finally {
                            rt.clearRenderState();
                        }
                        if (texId > 0) {
                            RENDER_TYPE_TEX_CACHE.put(rt, texId);
                        }
                    }
                }
            }

            // Pass 1: Entity thermal mask into dedicated RGBA16F + Depth24 FBO
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, maskFbo);
            RenderSystem.viewport(0, 0, width, height);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            GL11.glDepthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            RenderSystem.disableBlend();
            GL11.glDisable(GL11.GL_BLEND);
            RenderSystem.disableCull();
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GL11.glClearDepth(1.0D);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

            if (vertexCount > 0 && nucFreezeTimer <= 0.0F) {
                uploadEntityVertices();
                GlStateManager._glUseProgram(entityProgram);
                GL20.glUniformMatrix4fv(uEntProjLoc, false, projBuf);
                GL20.glUniformMatrix4fv(uEntMvLoc, false, modelViewBuf);
                GL20.glUniform1i(uEntTexLoc, 0);
                GlVaoSafety.bindVertexArray(entityVao);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);

                int lastBoundTexId = -1;
                int lastHasTex = -1;
                for (int i = 0; i < drawBatches.size(); i++) {
                    DrawBatch batch = drawBatches.get(i);
                    if (batch.count() <= 0) continue;
                    Integer cachedTex = RENDER_TYPE_TEX_CACHE.get(batch.type());
                    int texId = cachedTex != null ? cachedTex : 0;
                    int hasTex = texId > 0 ? 1 : 0;
                    if (hasTex != lastHasTex) {
                        GL20.glUniform1i(uEntHasTexLoc, hasTex);
                        lastHasTex = hasTex;
                    }
                    if (texId > 0 && texId != lastBoundTexId) {
                        GlStateManager._bindTexture(texId);
                        lastBoundTexId = texId;
                    }
                    GL11.glDrawArrays(GL11.GL_TRIANGLES, batch.startVertex(), batch.count());
                }
            }
            if (!loggedFirstDraw) {
                loggedFirstDraw = true;
                MainRegistry.LOGGER.info("RawThermalVision: first draw {}x{} | verts={} | entProg={} (proj={} mv={})",
                        width, height, vertexCount, entityProgram, uEntProjLoc, uEntMvLoc);
            } else if (!loggedFirstNonZeroVerts && vertexCount > 0) {
                loggedFirstNonZeroVerts = true;
                MainRegistry.LOGGER.info("RawThermalVision: first entity mask draw {}x{} | verts={}", width, height, vertexCount);
            }

            // Copy main color into sceneTex before overwriting main color
            if (nucFreezeTimer <= 0.0F) {
                GlShaderUtil.copyColorTexture2D(colorTex, sceneTex, width, height);
            }

            // Pass 2: LWIR Post-Process into mainRenderTarget
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, postFbo);
            RenderSystem.disableDepthTest();
            GlStateManager._glUseProgram(postProgram);

            GL20.glUniform1i(uDepthTex0Loc, 0);
            GL20.glUniform1i(uSceneColorLoc, 1);
            GL20.glUniform1i(uThermalMaskLoc, 2);
            GL20.glUniform1i(uPrevThermalLoc, 3);
            GL20.glUniformMatrix4fv(uProjLoc, false, projBuf);
            GL20.glUniformMatrix4fv(uModelViewInvLoc, false, modelViewInvBuf);
            GL20.glUniform3f(uCamPosLoc, camX, camY, camZ);
            GL20.glUniform2f(uResolutionLoc, (float) width, (float) height);
            GL20.glUniform1f(uVanillaFarLoc, com.hbm_m.client.compat.dh.DhOcclusionGpu.vanillaFarPlane());

            Minecraft mc = Minecraft.getInstance();
            float timeOfDay = mc.level != null ? (mc.level.getDayTime() % 24000L) : 6000.0F;
            float sunAngle = (timeOfDay / 24000.0F) * (float) (Math.PI * 2.0);
            float sunX = Mth.cos(sunAngle);
            float sunY = Mth.sin(sunAngle);
            float dayFactor = Mth.clamp((sunY + 0.15F) * 2.5F, 0.0F, 1.0F);
            float crossover = 1.0F - Mth.clamp(Math.abs(sunY) * 4.5F, 0.0F, 1.0F);
            float rainLevel = mc.level != null ? mc.level.getRainLevel(1.0F) : 0.0F;

            GL20.glUniform3f(uSunDirLoc, sunX, Math.max(0.05F, sunY), 0.25F);
            GL20.glUniform1f(uDayFactorLoc, dayFactor);
            GL20.glUniform1f(uCrossoverLoc, crossover);
            GL20.glUniform1f(uRainLevelLoc, rainLevel);
            GL20.glUniform1f(uTimeLoc, elapsedTime);
            GL20.glUniform1f(uFpnDriftLoc, fpnDrift);
            GL20.glUniform1f(uNucFreezeLoc, nucFreezeTimer > 0.0F ? 1.0F : 0.0F);
            GL20.glUniform1f(uAgcExposureLoc, agcExposure);

            int sampler = GlSamplerCompat.nearestClampSampler();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(depthTex);
            GlSamplerCompat.bind(0, sampler);

            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(sceneTex);
            GlSamplerCompat.bind(1, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GlStateManager._bindTexture(thermalMaskTex);
            GlSamplerCompat.bind(2, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE3);
            GlStateManager._bindTexture(prevThermalTex);
            GlSamplerCompat.bind(3, 0);

            RawFullscreenQuad.render();

            if (nucFreezeTimer <= 0.0F) {
                GlShaderUtil.copyColorTexture2D(colorTex, prevThermalTex, width, height);
            }
        } finally {
            for (int u = 0; u < 4; u++) {
                GlSamplerCompat.bind(u, prevSamplers[u]);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + u);
                GlStateManager._bindTexture(prevUnitTex[u]);
            }
            GlStateManager._activeTexture(prevActiveTex);

            GL11.glClearColor(prevClearColor[0], prevClearColor[1], prevClearColor[2], prevClearColor[3]);
            GL11.glClearDepth(prevClearDepth);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
            RenderSystem.viewport(prevViewportX, prevViewportY, prevViewportW, prevViewportH);
            RenderSystem.colorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);

            if (cullWasEnabled) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (depthTestWasEnabled) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (scissorWasEnabled) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            if (stencilWasEnabled) GL11.glEnable(GL11.GL_STENCIL_TEST); else GL11.glDisable(GL11.GL_STENCIL_TEST);
            RenderSystem.depthMask(prevDepthMask);
            RenderSystem.depthFunc(prevDepthFunc);
            ShaderBindResync.resetBlendModeToOpaque();
            GlStateManager._blendFuncSeparate(prevBlendSrcRgb, prevBlendDstRgb, prevBlendSrcAlpha, prevBlendDstAlpha);
            GL14.glBlendFuncSeparate(prevBlendSrcRgb, prevBlendDstRgb, prevBlendSrcAlpha, prevBlendDstAlpha);
            GL20.glBlendEquationSeparate(prevBlendEquation, prevBlendEqAlpha);
            if (blendWasEnabled) {
                RenderSystem.enableBlend();
                GL11.glEnable(GL11.GL_BLEND);
            } else {
                RenderSystem.disableBlend();
                GL11.glDisable(GL11.GL_BLEND);
            }

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
            GlVaoSafety.bindVertexArray(prevVao);
            GlStateManager._glUseProgram(prevProgram);
        }
    }

    private static void uploadEntityVertices() {
        if (entityVao == -1) {
            entityVao = GL30.glGenVertexArrays();
            entityVbo = GL15.glGenBuffers();
            GlVaoSafety.bindVertexArray(entityVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, entityVbo);
            int stride = FLOATS_PER_VERTEX * 4;
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 3, GL11.GL_FLOAT, false, stride, 12L);
            GL20.glEnableVertexAttribArray(2);
            GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, stride, 24L);
            GL20.glEnableVertexAttribArray(3);
            GL20.glVertexAttribPointer(3, 2, GL11.GL_FLOAT, false, stride, 32L);
        } else {
            GlVaoSafety.bindVertexArray(entityVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, entityVbo);
        }

        int needed = vertexCount * FLOATS_PER_VERTEX;
        if (uploadBuf.capacity() < needed) {
            int newCap = Math.max(needed, uploadBuf.capacity() * 2);
            uploadBuf = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        }
        uploadBuf.clear();
        uploadBuf.put(vertexData, 0, needed);
        uploadBuf.flip();
        if (needed > entityVboCapacityFloats) {
            entityVboCapacityFloats = Math.max(needed, Math.max(4096 * FLOATS_PER_VERTEX, entityVboCapacityFloats * 2));
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) entityVboCapacityFloats * 4L, GL15.GL_STREAM_DRAW);
        } else {
            // Buffer orphaning avoids implicit driver sync stalls on in-flight GPU draws
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) entityVboCapacityFloats * 4L, GL15.GL_STREAM_DRAW);
        }
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, uploadBuf);
    }

    private static boolean ensureTextures(int srcColorTex, int w, int h) {
        if (thermalMaskTex != -1 && maskW == w && maskH == h
                && sceneTex != -1 && sceneW == w && sceneH == h
                && prevThermalTex != -1 && prevW == w && prevH == h
                && lastSrcColorTex == srcColorTex) {
            return true;
        }
        lastSrcColorTex = srcColorTex;
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, srcColorTex);
            int internalFmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (internalFmt <= 0) internalFmt = GL11.GL_RGBA8;

            if (thermalMaskTex == -1 || maskW != w || maskH != h) {
                if (thermalMaskTex != -1) GL11.glDeleteTextures(thermalMaskTex);
                thermalMaskTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, thermalMaskTex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                if (maskDepthRbo != -1) {
                    GL30.glDeleteRenderbuffers(maskDepthRbo);
                    maskDepthRbo = -1;
                }
                maskW = w;
                maskH = h;
            }

            if (sceneTex == -1 || sceneW != w || sceneH != h || sceneFmt != internalFmt) {
                if (sceneTex != -1) GL11.glDeleteTextures(sceneTex);
                sceneTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneTex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                sceneW = w;
                sceneH = h;
                sceneFmt = internalFmt;
            }

            if (prevThermalTex == -1 || prevW != w || prevH != h || prevFmt != internalFmt) {
                if (prevThermalTex != -1) GL11.glDeleteTextures(prevThermalTex);
                prevThermalTex = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevThermalTex);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                prevW = w;
                prevH = h;
                prevFmt = internalFmt;
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
        }
        return true;
    }

    private static boolean ensureMaskFbo(int w, int h) {
        if (maskFbo == -1 || !GL30.glIsFramebuffer(maskFbo)) maskFbo = GL30.glGenFramebuffers();
        if (maskDepthRbo == -1) {
            int prevRbo = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
            try {
                maskDepthRbo = GL30.glGenRenderbuffers();
                GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, maskDepthRbo);
                GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL14.GL_DEPTH_COMPONENT24, w, h);
            } finally {
                GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, prevRbo);
            }
        }
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, maskFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, thermalMaskTex, 0);
            GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, maskDepthRbo);
            GL20.glDrawBuffers(FBO_DRAW_BUFFERS);
            return GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        }
    }

    private static boolean ensurePostFbo(int colorTex) {
        if (postFbo == -1 || !GL30.glIsFramebuffer(postFbo)) postFbo = GL30.glGenFramebuffers();
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, postFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTex, 0);
            GL20.glDrawBuffers(FBO_DRAW_BUFFERS);
            return GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        }
    }

    private static boolean ensurePrograms() {
        if (entityProgram == -1) {
            try {
                String vsh = GlShaderUtil.loadResource(RawThermalVision.class, "/assets/hbm_m/shaders/core/thermal_entity.vsh");
                String fsh = GlShaderUtil.loadResource(RawThermalVision.class, "/assets/hbm_m/shaders/core/thermal_entity.fsh");
                int prog = GlShaderUtil.createRasterProgram(vsh, fsh, Map.of(0, "aPos", 1, "aNormal", 2, "aUv", 3, "aHeatMeta"), "RawThermalEntity");
                if (prog == 0) return false;
                entityProgram = prog;
                uEntProjLoc = GL20.glGetUniformLocation(entityProgram, "uProj");
                uEntMvLoc = GL20.glGetUniformLocation(entityProgram, "uModelView");
                uEntTexLoc = GL20.glGetUniformLocation(entityProgram, "uTex");
                uEntHasTexLoc = GL20.glGetUniformLocation(entityProgram, "uHasTex");
            } catch (Throwable t) {
                MainRegistry.LOGGER.error("RawThermalVision: entity shader error:", t);
                return false;
            }
        }
        if (postProgram == -1) {
            try {
                String fsh = GlShaderUtil.loadResource(RawThermalVision.class, "/assets/hbm_m/shaders/core/thermal_lwir.fsh");
                int prog = GlShaderUtil.createRasterProgram(RawFullscreenQuad.VERTEX_SHADER_SOURCE, fsh, Map.of(0, "Position"), "RawThermalLWIR");
                if (prog == 0) return false;
                postProgram = prog;
                uDepthTex0Loc = GL20.glGetUniformLocation(postProgram, "uDepthTex0");
                uSceneColorLoc = GL20.glGetUniformLocation(postProgram, "uSceneColor");
                uThermalMaskLoc = GL20.glGetUniformLocation(postProgram, "uThermalMask");
                uPrevThermalLoc = GL20.glGetUniformLocation(postProgram, "uPrevThermal");
                uProjLoc = GL20.glGetUniformLocation(postProgram, "uProj");
                uModelViewInvLoc = GL20.glGetUniformLocation(postProgram, "uModelViewInv");
                uCamPosLoc = GL20.glGetUniformLocation(postProgram, "uCamPos");
                uResolutionLoc = GL20.glGetUniformLocation(postProgram, "uResolution");
                uVanillaFarLoc = GL20.glGetUniformLocation(postProgram, "uVanillaFar");
                uSunDirLoc = GL20.glGetUniformLocation(postProgram, "uSunDir");
                uDayFactorLoc = GL20.glGetUniformLocation(postProgram, "uDayFactor");
                uCrossoverLoc = GL20.glGetUniformLocation(postProgram, "uCrossover");
                uRainLevelLoc = GL20.glGetUniformLocation(postProgram, "uRainLevel");
                uTimeLoc = GL20.glGetUniformLocation(postProgram, "uTime");
                uFpnDriftLoc = GL20.glGetUniformLocation(postProgram, "uFpnDrift");
                uNucFreezeLoc = GL20.glGetUniformLocation(postProgram, "uNucFreeze");
                uAgcExposureLoc = GL20.glGetUniformLocation(postProgram, "uAgcExposure");
            } catch (Throwable t) {
                MainRegistry.LOGGER.error("RawThermalVision: LWIR shader error:", t);
                return false;
            }
        }
        return true;
    }

    public static void destroy() {
        vertexCount = 0;
        lastNanos = 0L;
        GlSamplerCompat.destroy();
        if (entityProgram != -1) { GL20.glDeleteProgram(entityProgram); entityProgram = -1; }
        if (postProgram != -1) { GL20.glDeleteProgram(postProgram); postProgram = -1; }
        if (entityVbo != -1) { GL15.glDeleteBuffers(entityVbo); entityVbo = -1; }
        entityVboCapacityFloats = 0;
        if (entityVao != -1) { GL30.glDeleteVertexArrays(entityVao); entityVao = -1; }
        if (maskFbo != -1) { GL30.glDeleteFramebuffers(maskFbo); maskFbo = -1; }
        if (maskDepthRbo != -1) { GL30.glDeleteRenderbuffers(maskDepthRbo); maskDepthRbo = -1; }
        if (postFbo != -1) { GL30.glDeleteFramebuffers(postFbo); postFbo = -1; }
        if (thermalMaskTex != -1) { GL11.glDeleteTextures(thermalMaskTex); thermalMaskTex = -1; maskW = -1; maskH = -1; }
        if (sceneTex != -1) { GL11.glDeleteTextures(sceneTex); sceneTex = -1; sceneW = -1; sceneH = -1; lastSrcColorTex = -1; }
        if (prevThermalTex != -1) { GL11.glDeleteTextures(prevThermalTex); prevThermalTex = -1; prevW = -1; prevH = -1; }
        RENDER_TYPE_TEX_CACHE.clear();
        ENTITY_COLLECTOR.clearCache();
        latched = false;
        consecutiveFailures = 0;
        lastDrawnRenderFrame = -1L;
        loggedFirstDraw = false;
        loggedFirstNonZeroVerts = false;
        loggedCollectError = false;
    }

    private static void pushVertex(float x, float y, float z, float nx, float ny, float nz, float u, float v, float heat, float relY) {
        int idx = vertexCount * FLOATS_PER_VERTEX;
        if (idx + FLOATS_PER_VERTEX > vertexData.length) {
            vertexData = Arrays.copyOf(vertexData, vertexData.length * 2);
        }
        vertexData[idx] = x;
        vertexData[idx + 1] = y;
        vertexData[idx + 2] = z;
        vertexData[idx + 3] = nx;
        vertexData[idx + 4] = ny;
        vertexData[idx + 5] = nz;
        vertexData[idx + 6] = u;
        vertexData[idx + 7] = v;
        vertexData[idx + 8] = heat;
        vertexData[idx + 9] = relY;
        vertexCount++;
    }

    private static final class EntityCollector implements MultiBufferSource {
        float currentBaseHeat = 1.10F;
        float entityMinY = 0.0F;
        float entityHeight = 1.8F;
        RenderType activeBatchType = null;
        int activeBatchStart = 0;
        ResourceLocation lastSolidTex = null;
        RenderType lastSolidType = null;

        RenderType getOrReuseSolidType(ResourceLocation tex) {
            if (!tex.equals(lastSolidTex) || lastSolidType == null) {
                lastSolidTex = tex;
                lastSolidType = RenderType.entitySolid(tex);
            }
            return lastSolidType;
        }
        private final QuadCaptureConsumer quadA = new QuadCaptureConsumer();
        private final QuadCaptureConsumer quadB = new QuadCaptureConsumer();
        private final NoOpConsumer noOpA = new NoOpConsumer();
        private final NoOpConsumer noOpB = new NoOpConsumer();
        private boolean quadToggle = false;
        private boolean noOpToggle = false;

        void resetQuad() {
            quadA.flushPending();
            quadA.qCount = 0;
            quadB.flushPending();
            quadB.qCount = 0;
        }

        void finishAllBatches() {
            resetQuad();
            if (activeBatchType != null && vertexCount > activeBatchStart) {
                drawBatches.add(new DrawBatch(activeBatchType, activeBatchStart, vertexCount - activeBatchStart));
            }
            activeBatchType = null;
            activeBatchStart = vertexCount;
        }

        private VertexConsumer nextNoOp() {
            noOpToggle = !noOpToggle;
            return noOpToggle ? noOpA : noOpB;
        }

        private static final byte CLASS_SKIP = 0;
        private static final byte CLASS_BODY = 1;
        private static final byte CLASS_ARMOR = 2;
        private static final byte CLASS_ITEM = 3;

        private final IdentityHashMap<RenderType, Byte> typeClassCache = new IdentityHashMap<>(64);
        private RenderType lastClassifiedType = null;
        private byte lastClassifiedKind = CLASS_SKIP;

        void clearCache() {
            typeClassCache.clear();
            lastClassifiedType = null;
            lastClassifiedKind = CLASS_SKIP;
            lastSolidTex = null;
            lastSolidType = null;
        }

        private byte classifyRenderType(RenderType type) {
            if (type == lastClassifiedType) {
                return lastClassifiedKind;
            }
            Byte cached = typeClassCache.get(type);
            byte kind;
            if (cached != null) {
                kind = cached;
            } else {
                // Extract ONLY the RenderType name before ':' — CompositeState.toString() always contains
                // "outline=AFFECTS_OUTLINE", which previously caused name.contains("outline") to drop 100% of entities!
                String rawName = type.toString().toLowerCase(Locale.ROOT);
                int colon = rawName.indexOf(':');
                String typeName = colon > 0 ? rawName.substring(0, colon) : rawName;
                if (typeName.contains("shadow") || typeName.contains("glint") || typeName.contains("foil")
                        || typeName.contains("outline") || typeName.contains("eyes")
                        || typeName.contains("text")) {
                    kind = CLASS_SKIP;
                } else if (typeName.contains("armor")) {
                    kind = CLASS_ARMOR;
                } else if (typeName.contains("item")) {
                    kind = CLASS_ITEM;
                } else {
                    kind = CLASS_BODY;
                }
                if (typeClassCache.size() > 1024) {
                    typeClassCache.clear();
                }
                typeClassCache.put(type, kind);
            }
            lastClassifiedType = type;
            lastClassifiedKind = kind;
            return kind;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            VertexFormat.Mode mode = type.mode();
            if (mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLES) {
                return nextNoOp();
            }
            byte kind = classifyRenderType(type);
            if (kind == CLASS_SKIP) {
                return nextNoOp();
            }
            resetQuad();
            if (activeBatchType != type) {
                if (activeBatchType != null && vertexCount > activeBatchStart) {
                    drawBatches.add(new DrawBatch(activeBatchType, activeBatchStart, vertexCount - activeBatchStart));
                }
                activeBatchType = type;
                activeBatchStart = vertexCount;
            }
            quadToggle = !quadToggle;
            QuadCaptureConsumer consumer = quadToggle ? quadA : quadB;
            consumer.triangleMode = (mode == VertexFormat.Mode.TRIANGLES);
            if (kind == CLASS_ARMOR) {
                consumer.heat = currentBaseHeat * 0.62F;
            } else if (kind == CLASS_ITEM) {
                consumer.heat = currentBaseHeat * 0.30F;
            } else {
                consumer.heat = currentBaseHeat;
            }
            consumer.minY = entityMinY;
            consumer.height = entityHeight;
            return consumer;
        }
    }

    static class QuadCaptureConsumer implements VertexConsumer {
        float heat = 0.88F;
        float minY = 0.0F;
        float height = 1.8F;
        boolean triangleMode = false;

        private final float[] qx = new float[4], qy = new float[4], qz = new float[4];
        private final float[] qnx = new float[4], qny = new float[4], qnz = new float[4];
        private final float[] qu = new float[4], qv = new float[4];
        private int qCount = 0;
        private static final int[] QUAD_ORDER = {0, 1, 2, 2, 3, 0};

        void reset() {
            hasPending = false;
            qCount = 0;
        }

        private float curX, curY, curZ, curU = 0.0F, curV = 0.0F, curNx = 0.0F, curNy = 1.0F, curNz = 0.0F;
        private boolean hasPending = false;

        void flushPending() {
            if (hasPending) {
                commitVertex();
                hasPending = false;
            }
        }

        private void commitVertex() {
            qx[qCount] = curX; qy[qCount] = curY; qz[qCount] = curZ;
            qnx[qCount] = curNx; qny[qCount] = curNy; qnz[qCount] = curNz;
            qu[qCount] = curU; qv[qCount] = curV;
            qCount++;
            if (triangleMode) {
                if (qCount == 3) {
                    for (int i = 0; i < 3; i++) {
                        float relY = (qy[i] - minY) / height;
                        pushVertex(qx[i], qy[i], qz[i], qnx[i], qny[i], qnz[i], qu[i], qv[i], heat, relY);
                    }
                    qCount = 0;
                }
            } else if (qCount == 4) {
                emitQuad();
                qCount = 0;
            }
        }

        private void emitQuad() {
            for (int i : QUAD_ORDER) {
                emit(qx[i], qy[i], qz[i], qnx[i], qny[i], qnz[i], qu[i], qv[i]);
            }
        }

        void emit(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            pushVertex(x, y, z, nx, ny, nz, u, v, heat, (y - minY) / height);
        }

        //? if < 1.21.1 {
        @Override public VertexConsumer vertex(double x, double y, double z) { curX = (float) x; curY = (float) y; curZ = (float) z; curU = 0; curV = 0; curNx = 0; curNy = 1; curNz = 0; return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { curU = u; curV = v; return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { curNx = x; curNy = y; curNz = z; return this; }
        @Override public void endVertex() { commitVertex(); }
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
        //?} else {
        /*@Override public VertexConsumer addVertex(float x, float y, float z) { flushPending(); curX = x; curY = y; curZ = z; curU = 0; curV = 0; curNx = 0; curNy = 1; curNz = 0; hasPending = true; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { curU = u; curV = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { curNx = x; curNy = y; curNz = z; return this; }
        *///?}
    }

    private static final class NoOpConsumer implements VertexConsumer {
        //? if < 1.21.1 {
        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
        //?} else {
        /*@Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
        *///?}
    }
}

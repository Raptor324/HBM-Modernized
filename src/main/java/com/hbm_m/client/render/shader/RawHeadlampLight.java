package com.hbm_m.client.render.shader;

import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.config.ModClothConfig.HeadlampQuality;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Screen-space incandescent spotlight pass for {@link com.hbm_m.powerarmor.ArmorNo9} (mining helmet).
 * Models tungsten filament thermal inertia (warm-up/cool-down), subtle helmet lag/parallax,
 * local block material lookup, reflector optics and lens glare.
 */
public final class RawHeadlampLight {
    private RawHeadlampLight() {}

    private static final int MAX_LIGHTS = 8;
    private static final HeadlampMaterials materials = new HeadlampMaterials();
    private static int uMaterialsLoc, uAtlasLoc, uGridSizeLoc, uRangeLoc, uDetailedShadowsLoc, uProjInvLoc;
    private static int uHandPassLoc, uPackHandLoc;
    private static int uMobPassLoc, uMobViewLoc;
    private static int uGridOffsetLoc;
    private static int uLightPassLoc, uLightBufferLoc;
    private static int lightFbo, lightTexture, lightWidth, lightHeight;
    private static final java.util.List<LivingEntity> candidates = new java.util.ArrayList<>();
    private static int pendingHandLights;
    private static final double MAX_PLAYER_DIST_SQ = 96.0 * 96.0;
    private static final int[] FBO_DRAW_BUFFERS = {GL30.GL_COLOR_ATTACHMENT0};
    private static final int MAX_CONSECUTIVE_FAILURES = 30;

    private static final float WARMUP_SECONDS = 0.11F;
    private static final float COOLDOWN_SECONDS = 0.28F;
    private static final float BOUNCE_RAY_DIST = 48.0F;

    private static final class LampState {
        float heat;
        Vec3 smoothDir;
        Vec3 lastOrigin;
        Vec3 bounce;
        boolean selected;
        Vec3 renderedOrigin;
        Vec3 renderedForward;
        boolean hasRenderedPose;
        boolean seenThisFrame;
    }

    private static final Map<UUID, LampState> lampStates = new HashMap<>();
    private static long lastFrameNanos = 0L;

    private static int program = -1, fbo = -1, nearestSampler = -1;
    private static int sceneTex = -1, sceneTexW = -1, sceneTexH = -1, sceneTexInternalFormat = -1;
    private static int uDepthTex0Loc = -1, uSceneColorLoc = -1;
    private static int uProjLoc = -1, uModelViewLoc = -1, uModelViewInvLoc = -1;
    private static int uCamPosLoc = -1, uResolutionLoc = -1, uVanillaFarLoc = -1;
    private static int uLightPosLoc = -1, uLightDirLoc = -1, uBouncePosLoc = -1, uLightCountLoc = -1;

    private static volatile boolean latched = false;
    private static boolean loggedFirstLight = false;
    private static final java.util.Set<String> loggedSkips = new java.util.HashSet<>();

    private static void logSkip(String reason) {
        if (loggedSkips.add(reason)) {
            MainRegistry.LOGGER.warn("RawHeadlampLight: skipped frame - {}", reason);
        }
    }
    private static int consecutiveFailures = 0;
    private static long lastDrawnRenderFrame = -1L;

    private static final Matrix4f hbmProjInv = new Matrix4f();
    private static final FloatBuffer projInvBuf = directFloats(16);
    private static final FloatBuffer projBuf = directFloats(16);
    private static final FloatBuffer modelViewBuf = directFloats(16);
    private static final FloatBuffer modelViewInvBuf = directFloats(16);
    private static final Matrix4f hbmProj = new Matrix4f(), hbmMv = new Matrix4f(), hbmMvInv = new Matrix4f();
    private static final Matrix4f vanillaCapturedProj = new Matrix4f(), vanillaCapturedMv = new Matrix4f();
    private static volatile boolean headSnapshotValid = false;
    private static volatile boolean vanillaMatricesValid = false;
    private static float camX, camY, camZ;

    private static final float[] lightPos = new float[MAX_LIGHTS * 4];
    private static final float[] lightDir = new float[MAX_LIGHTS * 4];
    private static final float[] bouncePos = new float[MAX_LIGHTS * 4];
    private static final float[] bounceColor = new float[MAX_LIGHTS * 3];
    private static int uBounceColorLoc;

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
        hbmProj.set(proj);
        //? if >=26.1 {
        /*// [26.x] Reverse-Z mit Tiefe 0..1 -> klassische Projektion (-1..1); passend dazu dreht ensureProgram die Tiefe um.
        hbmProj.set(new Matrix4f(1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -2, 0, 0, 0, 1, 1).mul(hbmProj));
        *///?}
        setMat(projBuf, hbmProj);
        hbmProj.invert(hbmProjInv); setMat(projInvBuf, hbmProjInv);
        hbmMv.set(mv); setMat(modelViewBuf, hbmMv);
        hbmMvInv.set(mv).invert(); setMat(modelViewInvBuf, hbmMvInv);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        camX = (float) (cam.x - Math.floor(cam.x));
        camY = (float) (cam.y - Math.floor(cam.y));
        camZ = (float) (cam.z - Math.floor(cam.z));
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

    private static final Matrix4f screenUnproj = new Matrix4f();
    private static final org.joml.Vector4f screenTmp = new org.joml.Vector4f();

    /**
     * World-space direction of the screen-center view ray for this frame,
     * derived from the captured {@code projection * modelView}. Exact both
     * under vanilla (bob baked into the projection) and under a shaderpack
     * (bob carried by the modelview). Returns null on degenerate matrices.
     */
    private static Vec3 screenCenterForward() {
        screenUnproj.set(hbmProj).mul(hbmMv).invert();
        screenTmp.set(0.0F, 0.0F, -1.0F, 1.0F);
        screenUnproj.transform(screenTmp);
        if (Math.abs(screenTmp.w) < 1.0e-6F) return null;
        double ax = screenTmp.x / screenTmp.w;
        double ay = screenTmp.y / screenTmp.w;
        double az = screenTmp.z / screenTmp.w;
        screenTmp.set(0.0F, 0.0F, 1.0F, 1.0F);
        screenUnproj.transform(screenTmp);
        if (Math.abs(screenTmp.w) < 1.0e-6F) return null;
        double dx = screenTmp.x / screenTmp.w - ax;
        double dy = screenTmp.y / screenTmp.w - ay;
        double dz = screenTmp.z / screenTmp.w - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-6) return null;
        return new Vec3(dx / len, dy / len, dz / len);
    }

    public static boolean isHelmetOn(LivingEntity entity, ItemStack head) {
        if (!(head.getItem() instanceof com.hbm_m.powerarmor.ArmorNo9)) return false;
        if (entity == Minecraft.getInstance().player) {
            // The server drives this helmet from enableHUD and synchronizes
            // that saved switch through ExtPropPacket. Equipment NBT can lag
            // behind on login when an already-on helmet needs no server edit.
            return com.hbm_m.extprop.HbmPlayerProps.getData((Player) entity).enableHUD;
        }
        var tag = com.hbm_m.platform.StackNbt.read(head);
        if (entity instanceof Player) {
            return tag != null && tag.getBoolean("isOn");
        }
        // On ArmorStands and mobs, fresh helmets without explicit "isOn=false" shine by default.
        return tag == null || !tag.contains("isOn") || tag.getBoolean("isOn");
    }

    public static void recordRenderedHelmet(LivingEntity entity, net.minecraft.client.model.geom.ModelPart head, boolean young, float pt) {
        LampState state = lampStates.get(entity.getUUID());
        if (state == null) {
            state = new LampState();
            state.smoothDir = entity.getViewVector(pt).normalize();
            lampStates.put(entity.getUUID(), state);
        }
        float bodyYaw = net.minecraft.util.Mth.rotLerp(pt, entity.yBodyRotO, entity.yBodyRot);
        Vec3[] pose = new Vec3[2];
        computeHelmetPose(entity, bodyYaw, head.x, head.y, head.z, head.xRot, head.yRot, head.zRot, young, pt, pose);
        state.renderedOrigin = pose[0];
        state.renderedForward = pose[1];
        state.hasRenderedPose = true;
    }

    /**
     * Rebuilds the lamp pose from the same model transform chain the renderer uses.
     * Shared by the live render hook and the culled-entity fallback, so a helmet that
     * drops out of the frustum keeps its real origin and aim instead of snapping to a
     * default direction. Head rotations are radians (ModelPart convention).
     */
    private static void computeHelmetPose(LivingEntity entity, float bodyYaw,
                                          float headX, float headY, float headZ,
                                          float headXRot, float headYRot, float headZRot,
                                          boolean young, float pt, Vec3[] out) {
        Vec3 pos = entity.getPosition(pt);
        double crouchOffset = (entity instanceof Player && entity.isCrouching()) ? -0.125 : 0.0;
        float modelScale = (entity instanceof Player) ? 0.9375F : 1.0F;
        Matrix4f mat = new Matrix4f()
                .rotateY((float) Math.toRadians(180.0F - bodyYaw))
                .scale(-modelScale, -modelScale, modelScale)
                .translate(0.0F, -1.501F, 0.0F);
        if (young) {
            mat.scale(0.75F, 0.75F, 0.75F);
            mat.translate(0.0F, 1.0F, 0.0F);
        }
        float px = 1.0F / 16.0F;
        mat.translate(headX * px, headY * px, headZ * px);
        if (headZRot != 0.0F || headYRot != 0.0F || headXRot != 0.0F) {
            mat.rotateZYX(headZRot, headYRot, headXRot);
        }
        mat.scale(px, px, px);

        org.joml.Vector4f flamePos = new org.joml.Vector4f(0.0F, -9.875F, -7.25F, 1.0F).mul(mat);
        org.joml.Vector4f fwdVec = new org.joml.Vector4f(0.0F, 0.0F, -1.0F, 0.0F).mul(mat);
        out[0] = pos.add(flamePos.x, flamePos.y + crouchOffset, flamePos.z);
        out[1] = new Vec3(fwdVec.x, fwdVec.y, fwdVec.z).normalize();
    }

    static boolean inLampRange(LivingEntity entity) {
        if (latched || lampStates.isEmpty()) return false;
        double radius = Math.max(entity.getBbWidth(), entity.getBbHeight()) * 0.75 + 0.5;
        double range = ModClothConfig.get().graphicEffects.headlampQuality.range + radius;
        Vec3 center = entity.getBoundingBox().getCenter();
        for (LampState lamp : lampStates.values()) {
            if (!lamp.selected) continue;
            if (lamp.bounce != null && lamp.bounce.distanceToSqr(center) < (11 + radius) * (11 + radius)) return true;
            Vec3 delta = center.subtract(lamp.lastOrigin);
            double distance = delta.length();
            // Pad the spill cone for motion between capture and the lighting pass.
            if (distance < range && (distance < 3 + radius
                    || delta.dot(lamp.smoothDir) + radius > distance * 0.54)) return true;
        }
        return false;
    }

    private static int collectLights(HeadlampQuality quality) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            lampStates.clear();
            return 0;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.min(0.1F, Math.max(0.001F, (now - lastFrameNanos) * 1.0e-9F));
        lastFrameNanos = now;

        for (LampState s : lampStates.values()) {
            s.seenThisFrame = false;
            s.selected = false;
        }

        float pt = com.hbm_m.platform.RenderHooks.getPartialTickRaw();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        int count = 0;

        candidates.clear();
        for (Entity ent : mc.level.entitiesForRendering()) {
            if (!(ent instanceof LivingEntity p)) continue;
            if (p.distanceToSqr(cam) > MAX_PLAYER_DIST_SQ) continue;
            if (p.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof com.hbm_m.powerarmor.ArmorNo9
                    || lampStates.containsKey(p.getUUID())) candidates.add(p);
        }
        if (candidates.size() > quality.maxLights) {
            candidates.sort(java.util.Comparator.comparingDouble(p -> p == mc.player ? -1 : p.distanceToSqr(cam)));
        }
        for (LivingEntity p : candidates) {

            ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
            boolean isOn = isHelmetOn(p, head);

            LampState state = lampStates.get(p.getUUID());
            if (!isOn && state == null) continue;

            if (state == null) {
                state = new LampState();
                state.smoothDir = p.getViewVector(pt).normalize();
                lampStates.put(p.getUUID(), state);
            }
            state.seenThisFrame = true;

            if (isOn) {
                state.heat = Math.min(1.0F, state.heat + dt / WARMUP_SECONDS);
            } else {
                state.heat = Math.max(0.0F, state.heat - dt / COOLDOWN_SECONDS);
            }

            if (state.heat <= 0.005F || count >= quality.maxLights) {
                continue;
            }

            boolean isLocalFirstPerson = (p == mc.player && mc.options.getCameraType().isFirstPerson());
            float walk = (p instanceof Player pl) ? net.minecraft.util.Mth.lerp(pt, pl.walkDistO, pl.walkDist) : 0.0F;
            float bob = (p instanceof Player pl) ? net.minecraft.util.Mth.lerp(pt, pl.oBob, pl.bob) : 0.0F;
            double sinWalk = Math.sin(walk * Math.PI);
            double absCosWalk = Math.abs(Math.cos(walk * Math.PI));

            Vec3 origin;
            Vec3 baseForward;
            if (!isLocalFirstPerson && state.hasRenderedPose
                    && !(p instanceof net.minecraft.world.entity.decoration.ArmorStand)) {
                origin = state.renderedOrigin;
                baseForward = state.renderedForward;
            } else if (isLocalFirstPerson) {
                // First person: the camera IS the head, so anchor the lamp to the
                // exact screen-center view axis of this frame (view bob included
                // through the captured matrices) instead of faking head bob with
                // hand-tuned sway terms. The old heuristic double-applied the bob
                // and swung the ground spot far more than vanilla's own bob. The
                // helmet model is not rendered in first person, so there is no
                // rendered pose to fall back on.
                Vec3 fwd = screenCenterForward();
                if (fwd == null) fwd = new Vec3(mc.gameRenderer.getMainCamera().getLookVector());
                Vec3 refUp = Math.abs(fwd.y) < 0.95 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
                Vec3 right = fwd.cross(refUp).normalize();
                Vec3 up = right.cross(fwd).normalize();
                // Lamp sits on the helmet brow, slightly above the eyes and only a
                // few centimetres forward: pushing it 0.15 blocks ahead put the
                // emitter past very close ceilings/walls, so the beam origin could
                // sit behind the surface it was supposed to light.
                origin = cam.add(up.scale(0.08)).add(fwd.scale(0.04));
                baseForward = fwd;
            } else if (p instanceof net.minecraft.world.entity.decoration.ArmorStand stand) {
                // An ArmorStand never tick-syncs yHeadRot (it stays 0, i.e. due south), so the
                // generic mob path below aims the beam the wrong way as soon as the stand leaves
                // the frustum and the render hook stops feeding us a rendered pose. Rebuild the
                // pose from its real body yaw plus the head pose instead.
                float standYaw = net.minecraft.util.Mth.rotLerp(pt, stand.yRotO, stand.getYRot());
                net.minecraft.core.Rotations hp = stand.getHeadPose();
                float deg2rad = (float) (Math.PI / 180.0);
                Vec3[] pose = new Vec3[2];
                computeHelmetPose(stand, standYaw,
                        0.0F, 1.0F, 0.0F,
                        hp.getX() * deg2rad, hp.getY() * deg2rad, hp.getZ() * deg2rad,
                        stand.isSmall(), pt, pose);
                origin = pose[0];
                baseForward = pose[1];
            } else {
                double yawRad = Math.toRadians(isLocalFirstPerson ? p.getViewYRot(pt) : net.minecraft.util.Mth.rotLerp(pt, p.yHeadRotO, p.yHeadRot));
                double pitchRad = Math.toRadians(p.getViewXRot(pt));
                double sinY = Math.sin(yawRad), cosY = Math.cos(yawRad);
                double sinP = Math.sin(pitchRad), cosP = Math.cos(pitchRad);
                Vec3 headForward = new Vec3(-sinY * cosP, -sinP, cosY * cosP);
                Vec3 headUp = new Vec3(-sinY * sinP, cosP, cosY * sinP);
                Vec3 right = headForward.cross(headUp).normalize();

                Vec3 eye = p.getEyePosition(pt);
                Vec3 neckPivot = new Vec3(eye.x, eye.y - 0.213, eye.z);
                origin = neckPivot
                        .add(headUp.scale(0.579 - absCosWalk * bob * 0.45))
                        .add(headForward.scale(0.44))
                        .add(right.scale(sinWalk * bob * 0.35));
                baseForward = headForward;
            }
            state.hasRenderedPose = false;

            Vec3 targetDir = baseForward;
            if (!isLocalFirstPerson && bob > 1.0e-4F) {
                Vec3 refUp = Math.abs(baseForward.y) < 0.95 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
                Vec3 right = baseForward.cross(refUp).normalize();
                Vec3 up = right.cross(baseForward).normalize();
                double pitchSway = -absCosWalk * bob * 0.28;
                double yawSway = sinWalk * bob * 0.22;
                targetDir = baseForward.add(up.scale(pitchSway)).add(right.scale(yawSway)).normalize();
            }

            float lagAlpha = 1.0F - (float) Math.exp(-dt * 20.0F);
            // A stand facing opposite its initial view vector can get stuck
            // forever when normalizing the interpolated direction each frame.
            state.smoothDir = state.lastOrigin == null || state.smoothDir.dot(targetDir) < -0.999
                    ? targetDir : state.smoothDir.lerp(targetDir, lagAlpha).normalize();
            state.lastOrigin = origin;

            state.selected = true;
            state.bounce = null;
            int base = count * 4;
            lightPos[base] = (float) (origin.x - Math.floor(cam.x));
            lightPos[base + 1] = (float) (origin.y - Math.floor(cam.y));
            lightPos[base + 2] = (float) (origin.z - Math.floor(cam.z));
            lightPos[base + 3] = state.heat;

            lightDir[base] = (float) state.smoothDir.x;
            lightDir[base + 1] = (float) state.smoothDir.y;
            lightDir[base + 2] = (float) state.smoothDir.z;
            lightDir[base + 3] = isLocalFirstPerson ? 1.0F : 0.0F;

            boolean bounce = quality == HeadlampQuality.HIGH
                    || (quality == HeadlampQuality.MEDIUM && isLocalFirstPerson);
            BlockHitResult hit = bounce ? mc.level.clip(new ClipContext(
                    origin,
                    origin.add(state.smoothDir.scale(Math.min(BOUNCE_RAY_DIST, quality.range))),
                    ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE,
                    p)) : null;
            if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                double hitDist = origin.distanceTo(hit.getLocation());
                Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                Vec3 bPos = hit.getLocation().add(normal.scale(0.35));
                state.bounce = bPos;
                var block = hit.getBlockPos();
                var material = mc.level.getBlockState(block).getMapColor(mc.level, block);
                int rgb = material == net.minecraft.world.level.material.MapColor.NONE ? 0x888888 : material.col;
                // Map colors approximate the average patch, avoiding a flicker
                // every time the central ray moves to a different atlas texel.
                for (int channel = 0; channel < 3; channel++) {
                    float value = ((rgb >> (16 - 8 * channel)) & 255) / 255f;
                    bounceColor[count * 3 + channel] = value * value;
                }
                float bPower = (float) (Math.max(0.0, -state.smoothDir.dot(normal))
                        / (1.0 + 0.18 * hitDist * hitDist));
                bouncePos[base] = (float) (bPos.x - Math.floor(cam.x));
                bouncePos[base + 1] = (float) (bPos.y - Math.floor(cam.y));
                bouncePos[base + 2] = (float) (bPos.z - Math.floor(cam.z));
                bouncePos[base + 3] = bPower;
            } else {
                bouncePos[base] = 0.0F;
                bouncePos[base + 1] = 0.0F;
                bouncePos[base + 2] = 0.0F;
                bouncePos[base + 3] = 0.0F;
            }
            count++;
        }

        candidates.clear();
        // Evict stale players or cooled-down off lamps
        Iterator<Map.Entry<UUID, LampState>> it = lampStates.entrySet().iterator();
        while (it.hasNext()) {
            LampState s = it.next().getValue();
            if (!s.seenThisFrame || s.heat <= 0.005F) {
                it.remove();
            }
        }

        return count;
    }

    public static void drawIfReady() {
        if (latched) return;
        long currentRenderFrame = com.hbm_m.client.render.IrisShadowBatchCollector.renderFrame();
        if (currentRenderFrame > 0 && lastDrawnRenderFrame == currentRenderFrame) {
            return;
        }
        pendingHandLights = 0;
        try {
            if (!fillFrameMatrices()) { logSkip("no frame matrices"); return; }
            HeadlampQuality quality = ModClothConfig.get().graphicEffects.headlampQuality;
            int lightCount = collectLights(quality);
            if (lightCount <= 0) return;
            if (!loggedFirstLight) {
                loggedFirstLight = true;
                MainRegistry.LOGGER.info("RawHeadlampLight: first lit frame, lights={}", lightCount);
            }

            var main = Minecraft.getInstance().getMainRenderTarget();
            if (main == null) return;
            int color = main.getColorTextureId();
            int depth = main.getDepthTextureId();
            int width = main.width;
            int height = main.height;
            if (color <= 0 || depth <= 0 || width <= 0 || height <= 0) { logSkip("main RT invalid"); return; }

            if (!ensureProgram()) { logSkip("program compile failed"); latched = true; return; }
            if (!RawFullscreenQuad.ensureQuad()) { logSkip("fullscreen quad init failed"); latched = true; return; }

            draw(color, depth, width, height, lightCount, quality, false);
            lastDrawnRenderFrame = currentRenderFrame;
            if (!ShaderCompatibilityDetector.isExternalShaderActive()
                    && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                pendingHandLights = lightCount;
            }
            consecutiveFailures = 0;
        } catch (Throwable t) {
            consecutiveFailures++;
            if (consecutiveFailures <= 3) {
                MainRegistry.LOGGER.warn("RawHeadlampLight: frame failed ({}):", consecutiveFailures, t);
            }
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                latched = true;
                MainRegistry.LOGGER.warn("RawHeadlampLight: permanently disabled after {} failures:", consecutiveFailures, t);
            }
        } finally {
            headSnapshotValid = false;
            vanillaMatricesValid = false;
        }
    }

    public static void drawVanillaHand() {
        int count = pendingHandLights;
        pendingHandLights = 0;
        if (count == 0 || lastDrawnRenderFrame != com.hbm_m.client.render.IrisShadowBatchCollector.renderFrame()) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        draw(main.getColorTextureId(), main.getDepthTextureId(), main.width, main.height,
                count, ModClothConfig.get().graphicEffects.headlampQuality, true);
    }

    private static void draw(int colorTex, int depthTex, int width, int height, int lightCount,
                             HeadlampQuality quality, boolean handPass) {
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthTestWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blendWasEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        int prevBlendSrcRgb = GL11.glGetInteger(GL20.GL_BLEND_SRC_RGB);
        int prevBlendDstRgb = GL11.glGetInteger(GL20.GL_BLEND_DST_RGB);
        int prevBlendSrcAlpha = GL11.glGetInteger(GL20.GL_BLEND_SRC_ALPHA);
        int prevBlendDstAlpha = GL11.glGetInteger(GL20.GL_BLEND_DST_ALPHA);
        int prevBlendEquation = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);

        int prevViewportX, prevViewportY, prevViewportW, prevViewportH;
        boolean[] prevColorMask = new boolean[4];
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
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0); int prevUnit0Tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1); int prevUnit1Tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        // A single fullscreen draw reads exactly its own destination pixel.
        // Mesh replay needs the original scene, so keep a copy for that path.
        var caps = GL.getCapabilities();
        boolean inPlace = (handPass || !HeadlampMobLayer.hasBatches())
                && (caps.OpenGL45 || caps.GL_ARB_texture_barrier);
        if ((!inPlace && !copySceneTexture(colorTex, width, height)) || !ensureFbo(colorTex)) {
            logSkip("scene copy or FBO setup failed");
            GlStateManager._activeTexture(GL13.GL_TEXTURE0); GlStateManager._bindTexture(prevUnit0Tex);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1); GlStateManager._bindTexture(prevUnit1Tex);
            GlStateManager._activeTexture(prevActiveTex);
            return;
        }

        int prevDepthSampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 0);
        int prevColorSampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 1);
        int prevMaterialSampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 2);
        int prevAtlasSampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 3);
        int prevLightSampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 4);
        GlStateManager._activeTexture(GL13.GL_TEXTURE4);
        int prevLight = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        int prevMaterials = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._activeTexture(GL13.GL_TEXTURE3);
        int prevAtlas = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.disableBlend();
            RenderSystem.viewport(0, 0, width, height);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);

            GlStateManager._glUseProgram(program);
            GL20.glUniform1i(uDepthTex0Loc, 0);
            GL20.glUniform1i(uSceneColorLoc, 1);
            GL20.glUniform1i(uMaterialsLoc, 2);
            GL20.glUniform1i(uGridSizeLoc, quality.gridSize);
            GL20.glUniform1i(uHandPassLoc, handPass ? 1 : 0);
            GL20.glUniform1i(uMobPassLoc, 0);
            GL20.glUniform1i(uPackHandLoc, ShaderCompatibilityDetector.isExternalShaderActive() ? 1 : 0);
            GL20.glUniform1f(uRangeLoc, quality.range);
            GL20.glUniform1i(uDetailedShadowsLoc, quality == HeadlampQuality.HIGH ? 1 : 0);
            GL20.glUniformMatrix4fv(uProjInvLoc, false, projInvBuf);
            GL20.glUniform1i(uAtlasLoc, 3);
            GL20.glUniformMatrix4fv(uProjLoc, false, projBuf);
            GL20.glUniformMatrix4fv(uModelViewLoc, false, modelViewBuf);
            GL20.glUniformMatrix4fv(uModelViewInvLoc, false, modelViewInvBuf);
            GL20.glUniform3f(uCamPosLoc, camX, camY, camZ);
            GL20.glUniform2f(uResolutionLoc, (float) width, (float) height);
            GL20.glUniform1f(uVanillaFarLoc, com.hbm_m.client.compat.dh.DhOcclusionGpu.vanillaFarPlane());
            GL20.glUniform4fv(uLightPosLoc, lightPos);
            GL20.glUniform4fv(uLightDirLoc, lightDir);
            GL20.glUniform4fv(uBouncePosLoc, bouncePos);
            GL20.glUniform3fv(uBounceColorLoc, bounceColor);
            GL20.glUniform1i(uLightCountLoc, lightCount);

            int sampler = ensureNearestSampler();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, materials.atlas());
            GL33.glBindSampler(3, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            materials.bind(quality.gridSize);
            materials.uploadOffset(uGridOffsetLoc);
            GL33.glBindSampler(2, sampler);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(depthTex);
            GL33.glBindSampler(0, sampler);
            GL33.glBindSampler(1, sampler);

            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(inPlace ? colorTex : sceneTex);
            GL20.glUniform1i(uLightBufferLoc, 4);
            boolean reduced = !handPass && quality != HeadlampQuality.HIGH;
            if (reduced) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE4);
                GL33.glBindSampler(4, sampler);
                reduced = prepareLightTarget((width + 1) / 2, (height + 1) / 2);
                if (reduced) {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                    RenderSystem.viewport(0, 0, lightWidth, lightHeight);
                    GL20.glUniform1i(uLightPassLoc, 1);
                    RawFullscreenQuad.render();
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, lightTexture);
                    RenderSystem.viewport(0, 0, width, height);
                }
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            }
            GL20.glUniform1i(uLightPassLoc, reduced ? 2 : 0);
            if (inPlace) GL45.glTextureBarrier();
            RawFullscreenQuad.render();
            if (!handPass) {
                GlStateManager._activeTexture(GL13.GL_TEXTURE3);
                HeadlampMobLayer.draw(uMobPassLoc, uMobViewLoc);
            }
        } finally {
            GL33.glBindSampler(0, prevDepthSampler);
            GL33.glBindSampler(1, prevColorSampler);
            GL33.glBindSampler(2, prevMaterialSampler);
            GL33.glBindSampler(3, prevAtlasSampler);
            GL33.glBindSampler(4, prevLightSampler);
            GlStateManager._activeTexture(GL13.GL_TEXTURE4);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevLight);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevMaterials);
            GlStateManager._activeTexture(GL13.GL_TEXTURE3);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevAtlas);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0); GlStateManager._bindTexture(prevUnit0Tex);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1); GlStateManager._bindTexture(prevUnit1Tex);
            GlStateManager._activeTexture(prevActiveTex);

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
            RenderSystem.viewport(prevViewportX, prevViewportY, prevViewportW, prevViewportH);
            RenderSystem.colorMask(prevColorMask[0], prevColorMask[1], prevColorMask[2], prevColorMask[3]);

            if (cullWasEnabled) RenderSystem.enableCull();
            if (depthTestWasEnabled) RenderSystem.enableDepthTest();
            RenderSystem.depthMask(prevDepthMask);
            RenderSystem.depthFunc(prevDepthFunc);
            GlStateManager._blendFuncSeparate(prevBlendSrcRgb, prevBlendDstRgb, prevBlendSrcAlpha, prevBlendDstAlpha);
            RenderSystem.blendEquation(prevBlendEquation);
            ShaderBindResync.resetBlendModeToOpaque();
            if (blendWasEnabled) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }

            GlVaoSafety.bindVertexArray(prevVao);
            GlStateManager._glUseProgram(prevProgram);
        }
    }

    private static boolean prepareLightTarget(int width, int height) {
        if (lightFbo == 0) {
            lightFbo = GL30.glGenFramebuffers();
            lightTexture = GL11.glGenTextures();
        }
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, lightFbo);
        if (width == lightWidth && height == lightHeight) return true;
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, lightTexture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, height, 0,
                GL11.GL_RGBA, GL30.GL_HALF_FLOAT, (ByteBuffer) null);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, lightTexture, 0);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) return false;
        lightWidth = width;
        lightHeight = height;
        return true;
    }

    private static boolean copySceneTexture(int srcColorTex, int w, int h) {
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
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
                // Preserve floating-point targets supplied by other renderers.
                int pixelType = (internalFmt == GL30.GL_RGBA16F || internalFmt == GL30.GL_RGB16F)
                        ? GL30.GL_HALF_FLOAT
                        : (internalFmt == GL30.GL_RGBA32F || internalFmt == GL30.GL_RGB32F)
                        ? GL11.GL_FLOAT
                        : GL11.GL_UNSIGNED_BYTE;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internalFmt, w, h, 0, GL11.GL_RGBA, pixelType, (ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                sceneTexW = w;
                sceneTexH = h;
                sceneTexInternalFormat = internalFmt;
            }
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
            GlStateManager._activeTexture(prevActive);
        }

        return GlShaderUtil.copyColorTexture2D(srcColorTex, sceneTex, w, h);
    }

    private static boolean ensureFbo(int colorTex) {
        if (fbo == -1) {
            fbo = GL30.glGenFramebuffers();
        }
        int prevDrawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevReadFb = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTex, 0);
        GL20.glDrawBuffers(FBO_DRAW_BUFFERS);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFb);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFb);
        return status == GL30.GL_FRAMEBUFFER_COMPLETE;
    }

    private static int ensureNearestSampler() {
        if (nearestSampler == -1) {
            nearestSampler = GL33.glGenSamplers();
            GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL33.glSamplerParameteri(nearestSampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        return nearestSampler;
    }

    private static boolean ensureProgram() {
        if (program != -1) return true;
        try {
            String fshSource = GlShaderUtil.loadResource(RawHeadlampLight.class, "/assets/hbm_m/shaders/core/headlamp_light.fsh");
            //? if >=26.1 {
            /*// [26.x] Der Tiefenpuffer ist umgekehrt (nah = 1, fern = 0), siehe storeFrameMatrices.
            fshSource = fshSource.replace("return textureLod(uDepthTex0, uv, 0.0).r;", "return 1.0 - textureLod(uDepthTex0, uv, 0.0).r;");
            *///?}
            int prog = GlShaderUtil.createRasterProgram(
                    GlShaderUtil.loadResource(RawHeadlampLight.class, "/assets/hbm_m/shaders/core/headlamp_light.vsh"),
                    fshSource,
                    java.util.Map.of(0, "Position", 1, "UV0"),
                    "RawHeadlampLight");
            if (prog == 0) return false;
            program = prog;
            uDepthTex0Loc = GL20.glGetUniformLocation(program, "uDepthTex0");
            uSceneColorLoc = GL20.glGetUniformLocation(program, "uSceneColor");
            uGridSizeLoc = GL20.glGetUniformLocation(program, "uGridSize");
            uGridOffsetLoc = GL20.glGetUniformLocation(program, "uGridOffset");
            uLightPassLoc = GL20.glGetUniformLocation(program, "uLightPass");
            uLightBufferLoc = GL20.glGetUniformLocation(program, "uLightBuffer");
            uHandPassLoc = GL20.glGetUniformLocation(program, "uHandPass");
            uMobPassLoc = GL20.glGetUniformLocation(program, "uMobPass");
            uMobViewLoc = GL20.glGetUniformLocation(program, "uMobView");
            uPackHandLoc = GL20.glGetUniformLocation(program, "uPackHand");
            uRangeLoc = GL20.glGetUniformLocation(program, "uRange");
            uDetailedShadowsLoc = GL20.glGetUniformLocation(program, "uDetailedShadows");
            uProjInvLoc = GL20.glGetUniformLocation(program, "uProjInv");
            uMaterialsLoc = GL20.glGetUniformLocation(program, "uMaterials");
            uAtlasLoc = GL20.glGetUniformLocation(program, "uAtlas");
            uProjLoc = GL20.glGetUniformLocation(program, "uProj");
            uModelViewLoc = GL20.glGetUniformLocation(program, "uModelView");
            uModelViewInvLoc = GL20.glGetUniformLocation(program, "uModelViewInv");
            uCamPosLoc = GL20.glGetUniformLocation(program, "uCamPos");
            uResolutionLoc = GL20.glGetUniformLocation(program, "uResolution");
            uVanillaFarLoc = GL20.glGetUniformLocation(program, "uVanillaFar");
            uLightPosLoc = GL20.glGetUniformLocation(program, "uLightPos[0]");
            uLightDirLoc = GL20.glGetUniformLocation(program, "uLightDir[0]");
            uBouncePosLoc = GL20.glGetUniformLocation(program, "uBouncePos[0]");
            uBounceColorLoc = GL20.glGetUniformLocation(program, "uBounceColor[0]");
            uLightCountLoc = GL20.glGetUniformLocation(program, "uLightCount");
            return true;
        } catch (Throwable t) {
            MainRegistry.LOGGER.error("RawHeadlampLight: shader compilation error:", t);
            return false;
        }
    }

    public static void destroy() {
        pendingHandLights = 0;
        latched = false;
        consecutiveFailures = 0;
        lastDrawnRenderFrame = -1L;
        headSnapshotValid = false;
        vanillaMatricesValid = false;
        loggedFirstLight = false;
        loggedSkips.clear();
        materials.destroy();
        if (lightFbo != 0) GL30.glDeleteFramebuffers(lightFbo);
        if (lightTexture != 0) GL11.glDeleteTextures(lightTexture);
        lightFbo = lightTexture = lightWidth = lightHeight = 0;
        candidates.clear();
        HeadlampMobLayer.destroy();
        lampStates.clear();
        lastFrameNanos = 0L;
        if (nearestSampler != -1) {
            GL33.glDeleteSamplers(nearestSampler);
            nearestSampler = -1;
        }
        if (program != -1) {
            GL20.glDeleteProgram(program);
            program = -1;
        }
        if (fbo != -1) {
            GL30.glDeleteFramebuffers(fbo);
            fbo = -1;
        }
        if (sceneTex != -1) {
            GL11.glDeleteTextures(sceneTex);
            sceneTex = -1;
            sceneTexW = -1;
            sceneTexH = -1;
        }
    }
}

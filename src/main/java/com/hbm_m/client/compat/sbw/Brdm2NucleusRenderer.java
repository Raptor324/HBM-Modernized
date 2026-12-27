package com.hbm_m.client.compat.sbw;

import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.hbm_m.client.render.entity.NucleusEntityPartVbo;
import com.hbm_m.client.render.shader.RawHeadlampLight;
import com.hbm_m.compat.sbw.Brdm2Entity;
import com.hbm_m.compat.sbw.Brdm2Skin;
import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Nucleus GPU VBO renderer for {@link Brdm2Entity}, including animated wheels, steering,
 * turret/barrel, winter snow chains &amp; barrel wrap, amphibious wave deflector &amp; waterjet shutter,
 * and the 3-canopy parachute during airdrop descent.
 */
public class Brdm2NucleusRenderer extends EntityRenderer<Brdm2Entity> {

    public static final float MODEL_SCALE = 1.30F;

    private static final ResourceLocation BRDM2_OBJ =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "models/entity/brdm2.obj");
    private static final ResourceLocation PARACHUTE_OBJ =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "models/weapons/parachute_triple.obj");
    private static final ResourceLocation CHUTE_TEX =
            ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "textures/models/soyuz_capsule/soyuz_chute.png");

    private final NucleusEntityPartVbo hull;
    private final NucleusEntityPartVbo steering;
    private final NucleusEntityPartVbo wheelLFront;
    private final NucleusEntityPartVbo wheelRFront;
    private final NucleusEntityPartVbo wheelLRear;
    private final NucleusEntityPartVbo wheelRRear;
    private final NucleusEntityPartVbo chainsLFront;
    private final NucleusEntityPartVbo chainsRFront;
    private final NucleusEntityPartVbo chainsLRear;
    private final NucleusEntityPartVbo chainsRRear;
    private final NucleusEntityPartVbo turret;
    private final NucleusEntityPartVbo barrel;
    private final NucleusEntityPartVbo barrelWrap;
    private final NucleusEntityPartVbo waveArms;
    private final NucleusEntityPartVbo waveArmsAft;
    private final NucleusEntityPartVbo waveDeflector;
    private final NucleusEntityPartVbo jetCover;
    private final NucleusEntityPartVbo exhaustL;
    private final NucleusEntityPartVbo exhaustR;
    private final NucleusEntityPartVbo parachute;
    private static float[] waterMaskTris;
    private static boolean waterMaskLoadFailed;

    static {
        com.hbm_m.client.render.cache.RenderCacheManager.register(reason -> {
            waterMaskTris = null;
            waterMaskLoadFailed = false;
        });
    }

    public Brdm2NucleusRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 1.6F * MODEL_SCALE;
        this.hull = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "hull");
        this.steering = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "steering");
        this.wheelLFront = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wheel_L_front");
        this.wheelRFront = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wheel_R_front");
        this.wheelLRear = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wheel_L_rear");
        this.wheelRRear = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wheel_R_rear");
        this.chainsLFront = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "snow_chains_wheel_L_front");
        this.chainsRFront = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "snow_chains_wheel_R_front");
        this.chainsLRear = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "snow_chains_wheel_L_rear");
        this.chainsRRear = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "snow_chains_wheel_R_rear");
        this.turret = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "turret");
        this.barrel = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "barrel");
        this.barrelWrap = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "barrel_cloth_wrap");
        this.waveArms = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wave_arms");
        this.waveArmsAft = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wave_arms_aft");
        this.waveDeflector = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "wave_deflector");
        this.jetCover = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "jet_cover");
        this.exhaustL = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "exhaust_L");
        this.exhaustR = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "exhaust_R");
        this.parachute = NucleusEntityPartVbo.loadPart(PARACHUTE_OBJ, "Parachute");
    }

    @Override
    public void render(@NotNull Brdm2Entity entity, float entityYaw, float partialTicks,
                       @NotNull PoseStack ps, @NotNull MultiBufferSource buffers, int packedLight) {
        Brdm2Skin skin = Brdm2Skin.fromOrdinal(entity.getSkin());
        ResourceLocation tex = skin.getTexture();
        boolean isWreck = entity.isWreck();
        if (isWreck) {
            tex = com.atsuishio.superbwarfare.client.renderer.TextureBrightnessHandler.INSTANCE
                    .getBrightenedTexture(tex, 0.3F);
        }
        boolean winter = skin == Brdm2Skin.WINTER;

        ps.pushPose();
        try {
            // SBW vehicleAxis convention (wheels stay planted on ground; only sprung hull rocks on recoil)
            float rootY = 1.2F * MODEL_SCALE;
            float pitchDeg = entity.getPitch(partialTicks);
            float rollDeg = entity.getRoll(partialTicks);
            ps.rotateAround(Axis.YP.rotationDegrees(-entityYaw), 0.0F, rootY, 0.0F);
            ps.rotateAround(Axis.XP.rotationDegrees(pitchDeg), 0.0F, rootY, 0.0F);
            ps.rotateAround(Axis.ZP.rotationDegrees(rollDeg), 0.0F, rootY, 0.0F);
            ps.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);

            float rawWater = entity.getWaterAnim(partialTicks);
            float suspHeave = isWreck ? 0.0F : entity.getSmoothSuspHeave(partialTicks);
            float suspPitch = isWreck ? 0.0F : entity.getSmoothSuspPitch(partialTicks);
            float suspRoll = isWreck ? 0.0F : entity.getSmoothSuspRoll(partialTicks);
            if (!isWreck && rawWater > 0.001F) {
                ps.translate(0.0F, suspHeave * rawWater, 0.0F);
                ps.rotateAround(Axis.XP.rotationDegrees(suspPitch * rawWater), 0.0F, 0.65F, 0.0F);
                ps.rotateAround(Axis.ZP.rotationDegrees(suspRoll * rawWater), 0.0F, 0.65F, 0.0F);
            }

            boolean drawWaterMask = !isWreck && (entity.isInWater() || rawWater > 0.01F);
            float heat = isWreck ? 0.0F : entity.getSmoothEngineHeat(partialTicks);
            boolean hasHeatGlow = heat > 0.01F;
            float[] heatRgb = hasHeatGlow ? sampleHeatColor(heat) : null;

            int draws = 0;
            NucleusEntityPartVbo.beginBrdm2(!drawWaterMask && !hasHeatGlow);
            try {
                float leftWheelRot = entity.getSmoothLeftWheel(partialTicks);
                float rightWheelRot = entity.getSmoothRightWheel(partialTicks);
                float steerDeg = entity.getSmoothRudder(partialTicks) * 35.0F;

                // Unsprung wheels stay planted on the ground with independent suspension travel
                float wFL = isWreck ? 0.0F : entity.getSmoothWheelSusp(0, partialTicks);
                float wFR = isWreck ? 0.0F : entity.getSmoothWheelSusp(1, partialTicks);
                float wRL = isWreck ? 0.0F : entity.getSmoothWheelSusp(2, partialTicks);
                float wRR = isWreck ? 0.0F : entity.getSmoothWheelSusp(3, partialTicks);
                draws += drawWheel(wheelLFront, winter ? chainsLFront : null, 0.9625F, 0.5765625F, 1.375F, wFL, steerDeg, leftWheelRot, ps, tex, packedLight, buffers);
                draws += drawWheel(wheelRFront, winter ? chainsRFront : null, -0.9625F, 0.5765625F, 1.375F, wFR, steerDeg, rightWheelRot, ps, tex, packedLight, buffers);
                draws += drawWheel(wheelLRear, winter ? chainsLRear : null, 0.9625F, 0.5765625F, -1.6875F, wRL, 0.0F, leftWheelRot, ps, tex, packedLight, buffers);
                draws += drawWheel(wheelRRear, winter ? chainsRRear : null, -0.9625F, 0.5765625F, -1.6875F, wRR, 0.0F, rightWheelRot, ps, tex, packedLight, buffers);

                // Sprung chassis (hull + turret + attachments) rocks on suspension & firing recoil
                ps.pushPose();
                float pitchKick = 0.0F;
                float rollKick = 0.0F;
                float dipY = 0.0F;
                float recoil = entity.getSmoothFireRecoil(partialTicks);
                if (recoil > 0.001F) {
                    float age = entity.getSmoothFireRecoilAge(partialTicks);
                    float spring = (float) Math.cos(age * 1.15F) * recoil;
                    double recoilRad = Math.toRadians(entity.getFireRecoilYaw());
                    pitchKick = -(float) Math.cos(recoilRad) * spring * 0.45F;
                    rollKick = -(float) Math.sin(recoilRad) * spring * 0.60F;
                    dipY = -Math.abs(recoil) * 0.012F;
                }
                float hullFactor = 1.0F - rawWater;
                float totalDipY = dipY + suspHeave * hullFactor;
                float totalPitch = pitchKick + suspPitch * hullFactor;
                float totalRoll = rollKick + suspRoll * hullFactor;
                if (Math.abs(totalDipY) > 0.0005F || Math.abs(totalPitch) > 0.01F || Math.abs(totalRoll) > 0.01F) {
                    ps.translate(0.0F, 0.65F + totalDipY, 0.0F);
                    ps.mulPose(Axis.XP.rotationDegrees(totalPitch));
                    ps.mulPose(Axis.ZP.rotationDegrees(totalRoll));
                    ps.translate(0.0F, -0.65F, 0.0F);
                }

                if (hasHeatGlow) {
                    com.hbm_m.client.render.weapon.WeaponPartVboRenderer.setHeatGlow(
                            heatRgb[0], heatRgb[1], heatRgb[2], heat * 0.85F, -2.65F, 0.35F);
                }
                draws += draw(hull, ps, tex, packedLight, buffers);

                boolean engineVibe = entity.engineRunning() && !isWreck;
                float vibeTime = entity.tickCount + partialTicks;
                float vibeAmp = engineVibe ? (0.35F + 0.85F * Mth.clamp(Math.abs(entity.getPower()), 0.0F, 1.0F)) : 0.0F;
                if (hasHeatGlow) {
                    com.hbm_m.client.render.weapon.WeaponPartVboRenderer.setHeatGlow(
                            heatRgb[0], heatRgb[1], heatRgb[2], Math.min(1.0F, heat * 1.15F), 0.0F, 0.0F);
                }
                draws += drawExhaust(exhaustL, ps, tex, packedLight, buffers, 0.869F, 1.585F, -1.79F, vibeTime, vibeAmp, 0.0F);
                draws += drawExhaust(exhaustR, ps, tex, packedLight, buffers, -0.869F, 1.585F, -1.79F, vibeTime, vibeAmp, 1.7F);
                if (hasHeatGlow) {
                    com.hbm_m.client.render.weapon.WeaponPartVboRenderer.clearHeatGlow();
                }

                if (steering != null) {
                    ps.pushPose();
                    // Final9 rim center (9.1, 45.1, 53.6) at 32 model units per block.
                    ps.translate(0.284375F, 1.409375F, 1.675F);
                    ps.mulPose(new org.joml.Quaternionf().fromAxisAngleDeg(0.0F, 0.942646F, -0.333794F, steerDeg * 4.0F));
                    ps.translate(-0.284375F, -1.409375F, -1.675F);
                    draws += draw(steering, ps, tex, packedLight, buffers);
                    ps.popPose();
                }

                // Turret + barrel (hidden on wreck after sympathetic detonation, matching SBW GeoVehicleRenderer)
                if (!(isWreck && entity.getSympatheticDetonated())) {
                    float turretYaw = entity.getSmoothTurretYaw(partialTicks);
                    float barrelPitch = entity.getSmoothTurretPitch(partialTicks);
                    ps.pushPose();
                    ps.translate(0.0F, 1.9375F, -0.3125F);
                    ps.mulPose(Axis.YP.rotationDegrees(turretYaw));
                    ps.translate(0.0F, -1.9375F, 0.3125F);
                    draws += draw(turret, ps, tex, packedLight, buffers);

                    ps.pushPose();
                    ps.translate(0.0F, 2.1875F, 0.33125F);
                    ps.mulPose(Axis.XP.rotationDegrees(barrelPitch));
                    float barrelKick = entity.getBarrelRetraction(partialTicks);
                    if (barrelKick > 0.0F) {
                        ps.translate(0.0F, 0.0F, -barrelKick);
                    }
                    ps.translate(0.0F, -2.1875F, -0.33125F);
                    draws += draw(barrel, ps, tex, packedLight, buffers);
                    if (winter) {
                        draws += draw(barrelWrap, ps, tex, packedLight, buffers);
                    }
                    float flash = !isWreck ? entity.getSmoothMuzzleFlash(partialTicks) : 0.0F;
                    if (flash > 0.01F && !com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isRenderingShadowPass()) {
                        renderMuzzleFlash(ps, buffers, flash, entity.isMuzzleFlashPkt(), entity.getMuzzleFlashRoll());
                    }
                    ps.popPose();
                    ps.popPose();
                }

                // Amphibious wave deflector & rear waterjet shutter
                float t = rawWater * rawWater * (3.0F - 2.0F * rawWater);

                ps.pushPose();
                ps.translate(0.0F, 1.2375F, 2.6875F);
                ps.mulPose(Axis.XP.rotationDegrees(-150.0F * t));
                ps.translate(0.0F, -1.2375F, -2.6875F);
                draws += draw(waveArms, ps, tex, packedLight, buffers);

                ps.pushPose();
                ps.translate(0.0F, 0.85335875F, 2.388104375F);
                ps.mulPose(Axis.XP.rotationDegrees(150.0F * t));
                ps.translate(0.0F, -0.85335875F, -2.388104375F);
                draws += draw(waveDeflector, ps, tex, packedLight, buffers);
                ps.popPose();
                ps.popPose();

                ps.pushPose();
                ps.translate(0.0F, 1.14375F, 2.58125F);
                ps.mulPose(Axis.XP.rotationDegrees(-150.0F * t));
                ps.translate(0.0F, -1.14375F, -2.58125F);
                draws += draw(waveArmsAft, ps, tex, packedLight, buffers);
                ps.popPose();

                ps.pushPose();
                ps.translate(0.0F, 1.2F, -2.85F);
                ps.mulPose(Axis.ZP.rotationDegrees(123.0F * t));
                ps.translate(0.0F, -1.2F, 2.85F);
                if (hasHeatGlow) {
                    com.hbm_m.client.render.weapon.WeaponPartVboRenderer.setHeatGlow(
                            heatRgb[0], heatRgb[1], heatRgb[2], Math.min(1.0F, heat * 1.15F), 0.0F, 0.0F);
                }
                draws += draw(jetCover, ps, tex, packedLight, buffers);
                if (hasHeatGlow) {
                    com.hbm_m.client.render.weapon.WeaponPartVboRenderer.clearHeatGlow();
                }
                ps.popPose();
                ps.popPose();

                // 3-canopy parachute during airdrop descent
                if (entity.isAirdropping() && parachute != null) {
                    double time = entity.level().getGameTime() + partialTicks;
                    float swayZ = (float) Math.sin(time * 0.05) * 4.0F;
                    float swayX = (float) Math.sin(time * 0.05 + Math.PI * 0.5) * 4.0F;
                    ps.pushPose();
                    ps.translate(0.0F, 0.2F, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(swayZ));
                    ps.mulPose(Axis.XP.rotationDegrees(swayX));
                    draws += draw(parachute, ps, CHUTE_TEX, packedLight, buffers);
                    ps.popPose();
                }
            } finally {
                com.hbm_m.client.render.weapon.WeaponPartVboRenderer.clearHeatGlow();
                NucleusEntityPartVbo.endBrdm2(draws);
            }
            if (drawWaterMask && !com.hbm_m.client.render.shader.RawThermalVision.isCollectingEntities()) {
                renderWaterMask(ps, buffers);
            }
        } finally {
            ps.popPose();
        }
        super.render(entity, entityYaw, partialTicks, ps, buffers, packedLight);
    }

    private static final float[][] HEAT_COLOR_STOPS = {
            { 0.00F, 0.65F, 0.10F, 0.02F },
            { 0.35F, 1.05F, 0.24F, 0.05F },
            { 0.70F, 1.75F, 0.52F, 0.10F },
            { 1.00F, 2.40F, 0.95F, 0.22F }
    };

    private static float[] sampleHeatColor(float heat) {
        float h = Mth.clamp(heat, 0.0F, 1.0F);
        for (int i = 0; i < HEAT_COLOR_STOPS.length - 1; i++) {
            float[] a = HEAT_COLOR_STOPS[i];
            float[] b = HEAT_COLOR_STOPS[i + 1];
            if (h <= b[0]) {
                float t = (h - a[0]) / (b[0] - a[0]);
                return new float[]{
                        Mth.lerp(t, a[1], b[1]),
                        Mth.lerp(t, a[2], b[2]),
                        Mth.lerp(t, a[3], b[3])
                };
            }
        }
        float[] last = HEAT_COLOR_STOPS[HEAT_COLOR_STOPS.length - 1];
        return new float[]{ last[1], last[2], last[3] };
    }

    private static float[] ensureWaterMaskLoaded() {
        if (waterMaskTris != null) {
            return waterMaskTris;
        }
        if (waterMaskLoadFailed) {
            return null;
        }
        com.hbm_m.client.model.nmesh.NMeshData nmesh = com.hbm_m.client.model.nmesh.NMeshLoader.load(BRDM2_OBJ);
        if (nmesh == null) {
            waterMaskLoadFailed = true;
            return null;
        }
        java.util.List<com.hbm_m.client.model.nmesh.NMeshData.SubMesh> subMeshes = nmesh.getSubMeshesForPart("water_mask");
        if (subMeshes.isEmpty()) {
            waterMaskLoadFailed = true;
            return null;
        }
        int totalIndices = 0;
        for (com.hbm_m.client.model.nmesh.NMeshData.SubMesh sm : subMeshes) {
            totalIndices += sm.indexCount();
        }
        int triCount = totalIndices / 3;
        if (triCount <= 0) {
            waterMaskLoadFailed = true;
            return null;
        }
        float[] coords = new float[triCount * 9];
        int out = 0;
        for (com.hbm_m.client.model.nmesh.NMeshData.SubMesh sm : subMeshes) {
            int ic = sm.indexCount();
            for (int i = 0; i + 2 < ic && out + 8 < coords.length; i += 3) {
                int i0 = sm.index(i);
                int i1 = sm.index(i + 1);
                int i2 = sm.index(i + 2);
                coords[out++] = sm.posX(i0);
                coords[out++] = sm.posY(i0);
                coords[out++] = sm.posZ(i0);
                coords[out++] = sm.posX(i1);
                coords[out++] = sm.posY(i1);
                coords[out++] = sm.posZ(i1);
                coords[out++] = sm.posX(i2);
                coords[out++] = sm.posY(i2);
                coords[out++] = sm.posZ(i2);
            }
        }
        waterMaskTris = coords;
        return coords;
    }

    private void renderWaterMask(PoseStack ps, MultiBufferSource buffers) {
        if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isRenderingShadowPass()) {
            return;
        }
        float[] coords = ensureWaterMaskLoaded();
        if (coords == null) {
            return;
        }
        com.mojang.blaze3d.vertex.VertexConsumer vc = buffers.getBuffer(net.minecraft.client.renderer.RenderType.waterMask());
        Matrix4f mat = ps.last().pose();
        for (int i = 0; i + 8 < coords.length; i += 9) {
            float x0 = coords[i], y0 = coords[i + 1], z0 = coords[i + 2];
            float x1 = coords[i + 3], y1 = coords[i + 4], z1 = coords[i + 5];
            float x2 = coords[i + 6], y2 = coords[i + 7], z2 = coords[i + 8];
            com.hbm_m.platform.RenderHooks.vertexPos(vc, mat, x0, y0, z0);
            com.hbm_m.platform.RenderHooks.vertexPos(vc, mat, x1, y1, z1);
            com.hbm_m.platform.RenderHooks.vertexPos(vc, mat, x2, y2, z2);
            com.hbm_m.platform.RenderHooks.vertexPos(vc, mat, x2, y2, z2);
        }
    }

    private static int drawWheel(NucleusEntityPartVbo wheel, NucleusEntityPartVbo chains,
                                  float px, float py, float pz, float suspY, float steerDeg, float spinRad,
                                  PoseStack ps, ResourceLocation tex, int light, MultiBufferSource buffers) {
        ps.pushPose();
        if (suspY != 0.0F) {
            ps.translate(0.0F, suspY, 0.0F);
        }
        ps.translate(px, py, pz);
        if (steerDeg != 0.0F) {
            ps.mulPose(Axis.YP.rotationDegrees(steerDeg));
        }
        ps.mulPose(Axis.XP.rotation(-spinRad));
        ps.translate(-px, -py, -pz);
        int draws = draw(wheel, ps, tex, light, buffers);
        if (chains != null) {
            draws += draw(chains, ps, tex, light, buffers);
        }
        ps.popPose();
        return draws;
    }

    public static void submitVehicleLights(net.minecraft.world.entity.Entity vehicle, float partialTicks) {
        if (!(vehicle instanceof Brdm2Entity entity)) return;
        if (entity.getEnergy() <= 0) return;
        if (entity.isWreck()) return;
        float heat = entity.getLightHeat(partialTicks);
        float tailHeat = entity.getTailLightHeat(partialTicks);
        float muzzleFlash = entity.getSmoothMuzzleFlash(partialTicks);
        if (heat <= 0.01F && tailHeat <= 0.01F && muzzleFlash <= 0.01F) return;
        float entityYaw = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitchDeg = entity.getPitch(partialTicks);
        float rollDeg = entity.getRoll(partialTicks);
        float rootY = 1.2F * MODEL_SCALE;
        float turretYaw = entity.getSmoothTurretYaw(partialTicks);
        float barrelPitch = entity.getSmoothTurretPitch(partialTicks);
        double ex = Mth.lerp(partialTicks, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTicks, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTicks, entity.zo, entity.getZ());

        Matrix4f bodyMat = new Matrix4f()
                .translate(0.0F, rootY, 0.0F)
                .rotate(Axis.YP.rotationDegrees(-entityYaw))
                .rotate(Axis.XP.rotationDegrees(pitchDeg))
                .rotate(Axis.ZP.rotationDegrees(rollDeg))
                .translate(0.0F, -rootY, 0.0F)
                .scale(MODEL_SCALE);

        float pitchKick = 0.0F;
        float rollKick = 0.0F;
        float dipY = 0.0F;
        float recoil = entity.getSmoothFireRecoil(partialTicks);
        if (recoil > 0.001F) {
            float age = entity.getSmoothFireRecoilAge(partialTicks);
            float spring = (float) Math.cos(age * 1.15F) * recoil;
            double recoilRad = Math.toRadians(entity.getFireRecoilYaw());
            pitchKick = -(float) Math.cos(recoilRad) * spring * 0.45F;
            rollKick = -(float) Math.sin(recoilRad) * spring * 0.60F;
            dipY = -Math.abs(recoil) * 0.012F;
        }
        float totalDipY = dipY + entity.getSmoothSuspHeave(partialTicks);
        float totalPitch = pitchKick + entity.getSmoothSuspPitch(partialTicks);
        float totalRoll = rollKick + entity.getSmoothSuspRoll(partialTicks);
        if (Math.abs(totalDipY) > 0.0005F || Math.abs(totalPitch) > 0.01F || Math.abs(totalRoll) > 0.01F) {
            bodyMat.translate(0.0F, 0.65F + totalDipY, 0.0F)
                    .rotate(Axis.XP.rotationDegrees(totalPitch))
                    .rotate(Axis.ZP.rotationDegrees(totalRoll))
                    .translate(0.0F, -0.65F, 0.0F);
        }

        if (heat > 0.01F) {
            Vector3f fwdBody = bodyMat.transformDirection(new Vector3f(0.0F, -0.07F, 1.0F)).normalize();
            Vec3 dirBody = new Vec3(fwdBody.x, fwdBody.y, fwdBody.z);

            Vector3f posL = bodyMat.transformPosition(new Vector3f(0.733F, 1.533F, 2.44F));
            RawHeadlampLight.submitExternalLight(new Vec3(ex + posL.x, ey + posL.y, ez + posL.z),
                    dirBody, heat, 2.2F, 0.45F, 1.8F, 1.0F);

            Vector3f posR = bodyMat.transformPosition(new Vector3f(-0.735F, 1.533F, 2.44F));
            RawHeadlampLight.submitExternalLight(new Vec3(ex + posR.x, ey + posR.y, ez + posR.z),
                    dirBody, heat, 2.2F, 0.45F, 1.8F, 1.0F);

            Matrix4f turretYawMat = new Matrix4f(bodyMat)
                    .translate(0.0F, 1.9375F, -0.3125F)
                    .rotate(Axis.YP.rotationDegrees(turretYaw))
                    .translate(0.0F, -1.9375F, 0.3125F);
            Matrix4f turretAimMat = new Matrix4f(turretYawMat)
                    .translate(0.0F, 2.1875F, 0.33125F)
                    .rotate(Axis.XP.rotationDegrees(barrelPitch))
                    .translate(0.0F, -2.1875F, -0.33125F);

            Vector3f posSearch = turretYawMat.transformPosition(new Vector3f(-0.209F, 2.200F, 0.35F));
            Vector3f fwdSearch = turretAimMat.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize();
            // Closed cabin roof in model units (32 units/block): X +/-25, Y 62, Z -28..48.
            Vector3f roof = bodyMat.transformPosition(new Vector3f(0, 62F / 32, 10F / 32));
            float kick = entity.getBarrelRetraction(partialTicks);
            Vector3f axisStart = turretAimMat.transformPosition(new Vector3f(0.75F / 32, 70F / 32, 12F / 32 - kick));
            var blocker = new RawHeadlampLight.VehicleBlocker(
                    new Vec3(ex + roof.x, ey + roof.y, ez + roof.z),
                    new Vec3(bodyMat.transformDirection(new Vector3f(1, 0, 0)).normalize()), 25F / 32 * MODEL_SCALE,
                    new Vec3(bodyMat.transformDirection(new Vector3f(0, 0, 1)).normalize()), 38F / 32 * MODEL_SCALE,
                    new Vec3(ex + axisStart.x, ey + axisStart.y, ez + axisStart.z),
                    31F / 32 * MODEL_SCALE, 1.35F / 32 * MODEL_SCALE);
            RawHeadlampLight.submitExternalLight(new Vec3(ex + posSearch.x, ey + posSearch.y, ez + posSearch.z),
                    new Vec3(fwdSearch.x, fwdSearch.y, fwdSearch.z), heat, 3.8F, 2.8F, 4.2F, 2.0F, blocker);
        }

        if (tailHeat > 0.01F) {
            Vector3f rearDir = bodyMat.transformDirection(new Vector3f(0.0F, -0.10F, -1.0F)).normalize();
            Vec3 dirRear = new Vec3(rearDir.x, rearDir.y, rearDir.z);

            Vector3f tailL = bodyMat.transformPosition(new Vector3f(0.9625F, 1.537F, -2.79F));
            RawHeadlampLight.submitExternalLight(new Vec3(ex + tailL.x, ey + tailL.y, ez + tailL.z),
                    dirRear, tailHeat, 0.35F, 0.25F, 0.75F, 3.0F);

            Vector3f tailR = bodyMat.transformPosition(new Vector3f(-0.9625F, 1.537F, -2.79F));
            RawHeadlampLight.submitExternalLight(new Vec3(ex + tailR.x, ey + tailR.y, ez + tailR.z),
                    dirRear, tailHeat, 0.35F, 0.25F, 0.75F, 3.0F);
        }

        if (muzzleFlash > 0.01F) {
            Matrix4f turretYawMat = new Matrix4f(bodyMat)
                    .translate(0.0F, 1.9375F, -0.3125F)
                    .rotate(Axis.YP.rotationDegrees(turretYaw))
                    .translate(0.0F, -1.9375F, 0.3125F);
            Matrix4f turretAimMat = new Matrix4f(turretYawMat)
                    .translate(0.0F, 2.1875F, 0.33125F)
                    .rotate(Axis.XP.rotationDegrees(barrelPitch))
                    .translate(0.0F, -2.1875F, -0.33125F);
            Vector3f tip = turretAimMat.transformPosition(Brdm2Entity.muzzleCenter(
                    entity.isMuzzleFlashPkt(), entity.getBarrelRetraction(partialTicks)));
            Vector3f fwd = turretAimMat.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize();
            RawHeadlampLight.submitExternalLight(new Vec3(ex + tip.x, ey + tip.y, ez + tip.z),
                    new Vec3(fwd.x, fwd.y, fwd.z), muzzleFlash * 1.4F, 1.2F, 1.4F, 2.2F, 1.0F);
        }
    }

    private static int drawExhaust(NucleusEntityPartVbo pipe, PoseStack ps, ResourceLocation tex,
                                   int light, MultiBufferSource buffers,
                                   float px, float py, float pz, float time, float amp, float phase) {
        if (pipe == null) return 0;
        if (amp <= 0.001F) {
            return draw(pipe, ps, tex, light, buffers);
        }
        float rx = (float) Math.sin(time * 2.1F + phase) * 0.75F * amp;
        float rz = (float) Math.cos(time * 2.7F + phase) * 0.55F * amp;
        float dy = (float) Math.sin(time * 3.1F + phase) * 0.004F * amp;
        ps.pushPose();
        ps.translate(px, py + dy, pz);
        ps.mulPose(Axis.XP.rotationDegrees(rx));
        ps.mulPose(Axis.ZP.rotationDegrees(rz));
        ps.translate(-px, -py, -pz);
        int draws = draw(pipe, ps, tex, light, buffers);
        ps.popPose();
        return draws;
    }

    private static void renderMuzzleFlash(PoseStack ps, MultiBufferSource buffers,
                                          float intensity, boolean isPkt, float rollDeg) {
        ps.pushPose();
        // The barrel pose already includes recoil.
        Vector3f tip = Brdm2Entity.muzzleCenter(isPkt, 0.0F);
        ps.translate(tip.x, tip.y, tip.z);
        ps.mulPose(Axis.ZP.rotationDegrees(rollDeg));

        float scale = (isPkt ? 0.52F : 1.05F) * (0.55F + 0.45F * intensity);
        float len = 0.72F * scale;
        float r0 = 0.14F * scale;
        float r1 = 0.025F * scale;
        float a0 = Math.min(1.0F, 0.92F * intensity);

        com.mojang.blaze3d.vertex.VertexConsumer vc = buffers.getBuffer(net.minecraft.client.renderer.RenderType.lightning());
        Matrix4f mat = ps.last().pose();

        for (int i = 0; i < 4; i++) {
            double ang = i * (Math.PI / 4.0D);
            float cx = (float) Math.cos(ang);
            float cy = (float) Math.sin(ang);
            // Outer orange-red flame fin
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, -cx * r0, -cy * r0, 0.0F, 1.0F, 0.45F, 0.08F, a0);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, cx * r0, cy * r0, 0.0F, 1.0F, 0.45F, 0.08F, a0);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, cx * r1, cy * r1, len, 1.0F, 0.20F, 0.02F, 0.0F);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, -cx * r1, -cy * r1, len, 1.0F, 0.20F, 0.02F, 0.0F);

            // Inner white-yellow hot core
            float cr0 = r0 * 0.52F;
            float cr1 = r1 * 0.35F;
            float clen = len * 0.62F;
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, -cx * cr0, -cy * cr0, 0.0F, 1.0F, 0.96F, 0.72F, a0);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, cx * cr0, cy * cr0, 0.0F, 1.0F, 0.96F, 0.72F, a0);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, cx * cr1, cy * cr1, clen, 1.0F, 0.85F, 0.30F, 0.0F);
            com.hbm_m.platform.RenderHooks.vertexColor(vc, mat, -cx * cr1, -cy * cr1, clen, 1.0F, 0.85F, 0.30F, 0.0F);
        }
        ps.popPose();
    }

    public static void wreck(PoseStack ps, MultiBufferSource buffers, int light, float pitch) {
        var tex = com.atsuishio.superbwarfare.client.renderer.TextureBrightnessHandler.INSTANCE
                .getBrightenedTexture(Brdm2Skin.fromOrdinal(0).getTexture(), 0.3F);
        ps.pushPose();
        try {
            ps.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
            ps.translate(0, -1.9375F, 0.3125F);
            int draws = 0;
            NucleusEntityPartVbo.beginBrdm2();
            try {
                draws += draw(WreckParts.TURRET, ps, tex, light, buffers);
                ps.rotateAround(Axis.XP.rotationDegrees(pitch), 0, 2.1875F, 0.33125F);
                draws += draw(WreckParts.BARREL, ps, tex, light, buffers);
            } finally {
                NucleusEntityPartVbo.endBrdm2(draws);
            }
        } finally {
            ps.popPose();
        }
    }

    private static class WreckParts {
        static final NucleusEntityPartVbo TURRET = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "turret");
        static final NucleusEntityPartVbo BARREL = NucleusEntityPartVbo.loadPart(BRDM2_OBJ, "barrel");
    }

    private static int draw(NucleusEntityPartVbo part, PoseStack ps, ResourceLocation tex,
                             int light, MultiBufferSource buffers) {
        return part != null && part.render(ps, tex, light, buffers) ? 1 : 0;
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull Brdm2Entity entity) {
        return Brdm2Skin.fromOrdinal(entity.getSkin()).getTexture();
    }
}

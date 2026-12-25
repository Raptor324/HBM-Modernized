package com.hbm_m.client.render.armor;

import com.hbm_m.armormod.item.jetpack.JetpackModular;
import com.hbm_m.armormod.item.jetpack.JetpackModular.JetpackMode;
import com.hbm_m.armormod.item.jetpack.JetpackPart.EnumJetpackPart;
import com.hbm_m.client.ClientRenderHandler;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.item.weapon.sedna.factory.XFactoryJetpack;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Clean 1:1 counterpart to 1.7.10 {@code ModelJetpackModular}: renders the modular jetpack OBJ
 * chassis, installed tank/extension/thruster/stabilizer/wing modules, Fatman mini-nuke ordnance
 * on {@code WINGS_BOMB}, wing extension interpolation, and 3-ring additive engine plumes.
 */
public final class ModularJetpackRenderer implements ArmorAccessoryRenderer {

    public static final ModularJetpackRenderer INSTANCE = new ModularJetpackRenderer();

    private static final ResourceLocation JETPACK_OBJ = rl("hbm_m:models/armor/jetpack.obj");
    private static final ResourceLocation FATMAN_OBJ = rl("hbm_m:models/weapons/fatman.obj");
    private static final ResourceLocation FATMAN_MININUKE_TEX = rl("hbm_m:textures/models/weapons/fatman_mininuke.png");

    private static final ResourceLocation TEX_BASE = rl("hbm_m:textures/models/jetpack/jetpack_base.png");
    private static final ResourceLocation TEX_THRUSTER = rl("hbm_m:textures/models/jetpack/jetpack_thruster.png");
    private static final ResourceLocation TEX_THRUSTER_LARGE = rl("hbm_m:textures/models/jetpack/jetpack_thruster_large.png");
    private static final ResourceLocation TEX_TANK = rl("hbm_m:textures/models/jetpack/jetpack_tank.png");
    private static final ResourceLocation TEX_STABILIZER = rl("hbm_m:textures/models/jetpack/jetpack_stabilizer.png");
    private static final ResourceLocation TEX_WINGS = rl("hbm_m:textures/models/jetpack/jetpack_wings.png");
    private static final ResourceLocation TEX_LMG = rl("hbm_m:textures/models/jetpack/jetpack_lmg.png");
    private static final ResourceLocation TEX_HMG = rl("hbm_m:textures/models/jetpack/jetpack_hmg.png");
    private static final ResourceLocation TEX_LASER = rl("hbm_m:textures/models/jetpack/jetpack_laser.png");
    private static final ResourceLocation TEX_ROCKET = rl("hbm_m:textures/models/jetpack/jetpack_rocket.png");
    private static final ResourceLocation TEX_BOMB = rl("hbm_m:textures/models/jetpack/jetpack_bomb.png");

    private static final float[] PLUME_COS = new float[8];
    private static final float[] PLUME_SIN = new float[8];
    static {
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI * 0.25D;
            PLUME_COS[i] = (float) Math.cos(angle);
            PLUME_SIN[i] = (float) Math.sin(angle);
        }
    }

    private ModularJetpackRenderer() {}

    private static ResourceLocation rl(String path) {
        return ResourceLocation.tryParse(path);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       LivingEntity entity, HumanoidModel<?> parentModel,
                       EquipmentSlot slot, ItemStack stack, float partialTick) {
        renderOnBody(pose, buffer, light, entity, parentModel, stack, partialTick);
    }

    public static void renderOnBody(PoseStack pose, MultiBufferSource buffer, int light, LivingEntity entity,
                                    HumanoidModel<?> model, ItemStack stack, float partialTick) {
        double extension = 0D;
        boolean enginesOn = false;
        if (entity instanceof Player player) {
            HbmPlayerProps props = HbmPlayerProps.getData(player);
            extension = props.prevWingExtension + (props.wingExtension - props.prevWingExtension) * partialTick;
            enginesOn = props.jetpackPowered && !ShaderCompatibilityDetector.isRenderingShadowPass();
        }
        double wings = (1D - extension) * 12D;

        pose.pushPose();
        HumanoidBoneTransforms.applyBody(pose, model, true);

        ArmorObjModel jetpack = ArmorObjModel.get(JETPACK_OBJ);
        jetpack.renderPart("Base", pose, buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_BASE)), light, 1F, 1F, 1F, 1F);

        EnumJetpackPart thruster = JetpackModular.getInstalledThruster(stack);
        EnumJetpackPart tank = JetpackModular.getInstalledTank(stack);
        EnumJetpackPart flightModel = JetpackModular.getInstalledFlightModel(stack);

        if (thruster == EnumJetpackPart.THRUSTERS) {
            jetpack.renderPart("Thrusters", pose, buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_THRUSTER)), light, 1F, 1F, 1F, 1F);
            if (enginesOn) {
                VertexConsumer vc = buffer.getBuffer(ClientRenderHandler.CustomRenderTypes.ADDITIVE_TRIANGLES_NOCULL);
                double len1 = 0.8D + entity.getRandom().nextDouble() * 0.4D;
                double len2 = 0.8D + entity.getRandom().nextDouble() * 0.4D;
                renderPlume(pose, vc, 7, 15, 5, 1F, 0.8F, 0.2F, 0.75D, len1);
                renderPlume(pose, vc, 7, 15, 5, 0.25F, 0.2F, 0.05F, 1.5D, len1);
                renderPlume(pose, vc, -7, 15, 5, 1F, 0.8F, 0.2F, 0.75D, len2);
                renderPlume(pose, vc, -7, 15, 5, 0.25F, 0.2F, 0.05F, 1.5D, len2);
            }
        }
        if (thruster == EnumJetpackPart.THRUSTER_LARGE) {
            jetpack.renderPart("ThrusterLarge", pose, buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_THRUSTER_LARGE)), light, 1F, 1F, 1F, 1F);
            if (enginesOn) {
                VertexConsumer vc = buffer.getBuffer(ClientRenderHandler.CustomRenderTypes.ADDITIVE_TRIANGLES_NOCULL);
                double len = 0.8D + entity.getRandom().nextDouble() * 0.4D;
                renderPlume(pose, vc, 0, 23, 8, 0.2F, 0.8F, 1F, 1.5D, len);
                renderPlume(pose, vc, 0, 23, 8, 0.05F, 0.2F, 0.25F, 3.0D, len);
            }
        }
        if (tank != null) {
            VertexConsumer tankVc = buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_TANK));
            jetpack.renderPart("Tank", pose, tankVc, light, 1F, 1F, 1F, 1F);
            if (JetpackModular.isPartInstalled(stack, EnumJetpackPart.EXTENSION_TANKS)) {
                jetpack.renderPart("ExtensionTanks", pose, tankVc, light, 1F, 1F, 1F, 1F);
            }
        }
        if (flightModel == EnumJetpackPart.STABILIZER) {
            jetpack.renderPart("Stabilizer", pose, buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_STABILIZER)), light, 1F, 1F, 1F, 1F);
            JetpackMode mode = JetpackModular.getMode(stack);
            if (enginesOn && (mode == JetpackMode.STABILIZER || mode == JetpackMode.STABILIZER_HOVER)) {
                VertexConsumer vc = buffer.getBuffer(ClientRenderHandler.CustomRenderTypes.ADDITIVE_TRIANGLES_NOCULL);
                double len1 = 1.2D + entity.getRandom().nextDouble() * 0.4D;
                double len2 = 1.2D + entity.getRandom().nextDouble() * 0.4D;
                renderPlume(pose, vc, 9, 14, 9, 1F, 0.4F, 0.2F, 0.375D, len1);
                renderPlume(pose, vc, 9, 14, 9, 0.25F, 0.1F, 0.05F, 0.625D, len1);
                renderPlume(pose, vc, -9, 14, 9, 1F, 0.4F, 0.2F, 0.375D, len2);
                renderPlume(pose, vc, -9, 14, 9, 0.25F, 0.1F, 0.05F, 0.625D, len2);
            }
        }
        if (flightModel != null && flightModel.isWings()) {
            renderWings(pose, buffer, light, jetpack, flightModel, wings, stack);
        }

        pose.popPose();
    }

    private record WingWeaponVisual(ResourceLocation texture, String leftPart, String rightPart) {}

    private static final WingWeaponVisual WEAPON_LMG = new WingWeaponVisual(TEX_LMG, "LMGLeft", "LMGRight");
    private static final WingWeaponVisual WEAPON_HMG = new WingWeaponVisual(TEX_HMG, "HMGLeft", "HMGRight");
    private static final WingWeaponVisual WEAPON_LASER = new WingWeaponVisual(TEX_LASER, "LaserLeft", "LaserRight");
    private static final WingWeaponVisual WEAPON_ROCKET = new WingWeaponVisual(TEX_ROCKET, "RocketLeft", "RocketRight");
    private static final WingWeaponVisual WEAPON_BOMB = new WingWeaponVisual(TEX_BOMB, "BombLeft", "BombRight");

    private static WingWeaponVisual wingWeaponVisual(EnumJetpackPart flightModel) {
        return switch (flightModel) {
            case WINGS_LMG -> WEAPON_LMG;
            case WINGS_HMG -> WEAPON_HMG;
            case WINGS_LASER -> WEAPON_LASER;
            case WINGS_ROCKET -> WEAPON_ROCKET;
            case WINGS_BOMB -> WEAPON_BOMB;
            default -> null;
        };
    }

    private static void renderWings(PoseStack pose, MultiBufferSource buffer, int light, ArmorObjModel jetpack,
                                    EnumJetpackPart flightModel, double wings, ItemStack stack) {
        WingWeaponVisual weapon = wingWeaponVisual(flightModel);

        VertexConsumer wingVc = buffer.getBuffer(RenderType.armorCutoutNoCull(TEX_WINGS));
        pose.pushPose();
        pose.translate(-wings, 0, 0);
        jetpack.renderPart("WingLeft", pose, wingVc, light, 1F, 1F, 1F, 1F);
        if (weapon != null) {
            jetpack.renderPart(weapon.leftPart(), pose, buffer.getBuffer(RenderType.armorCutoutNoCull(weapon.texture())), light, 1F, 1F, 1F, 1F);
        }
        pose.popPose();

        pose.pushPose();
        pose.translate(wings, 0, 0);
        jetpack.renderPart("WingRight", pose, wingVc, light, 1F, 1F, 1F, 1F);
        if (weapon != null) {
            jetpack.renderPart(weapon.rightPart(), pose, buffer.getBuffer(RenderType.armorCutoutNoCull(weapon.texture())), light, 1F, 1F, 1F, 1F);
        }
        pose.popPose();

        if (flightModel == EnumJetpackPart.WINGS_BOMB && XFactoryJetpack.MAG_BOMB != null) {
            int amount = XFactoryJetpack.MAG_BOMB.getAmount(stack, null);
            ArmorObjModel fatman = ArmorObjModel.get(FATMAN_OBJ);
            VertexConsumer nukeVc = buffer.getBuffer(RenderType.armorCutoutNoCull(FATMAN_MININUKE_TEX));
            if (amount >= 2) {
                renderMiniNuke(pose, fatman, nukeVc, light, -wings + 23D, 3D, -3D);
            }
            if (amount >= 1) {
                renderMiniNuke(pose, fatman, nukeVc, light, wings - 23D, 3D, -3D);
            }
        }
    }

    private static void renderMiniNuke(PoseStack pose, ArmorObjModel fatman, VertexConsumer vc, int light,
                                       double x, double y, double z) {
        pose.pushPose();
        pose.translate(x, y, z);
        HumanoidBoneTransforms.rotateXDeg(pose, 90F);
        pose.scale(3F, 3F, 3F);
        fatman.renderPart("MiniNuke", pose, vc, light, 1F, 1F, 1F, 1F);
        pose.popPose();
    }

    /** Original 1.7.10 {@code ModelJetpackModular.renderEnginePlume}: 3-ring bulged plume + 5x bright nozzle core. */
    private static void renderPlume(PoseStack pose, VertexConsumer vc, double x, double y, double z,
                                    float r, float g, float b, double scale, double length) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale((float) scale, (float) (scale * length), (float) scale);
        org.joml.Matrix4f mat = pose.last().pose();

        int ir = Math.min(255, Math.max(0, (int) (r * 255F)));
        int ig = Math.min(255, Math.max(0, (int) (g * 255F)));
        int ib = Math.min(255, Math.max(0, (int) (b * 255F)));
        int cr = Math.min(255, Math.max(0, (int) (r * 5F * 255F)));
        int cg = Math.min(255, Math.max(0, (int) (g * 5F * 255F)));
        int cb = Math.min(255, Math.max(0, (int) (b * 5F * 255F)));

        float ring1 = 0.8F;
        float ring2 = 1.0F;
        float ring3 = 0.125F;
        float ringDist = 1.5F;
        float endDist = 5.0F;
        int ringAlpha = 191; // 0.75F

        for (int i = 0; i < 8; i++) {
            int next = (i + 1) & 7;
            float c0 = PLUME_COS[i], s0 = PLUME_SIN[i];
            float c1 = PLUME_COS[next], s1 = PLUME_SIN[next];

            // Inner 5x-bright nozzle core -> ring1
            RenderHooks.vertexColor(vc, mat, c0 * ring1, 0F, s0 * ring1, ir, ig, ib, 255);
            RenderHooks.vertexColor(vc, mat, 0F, 0F, 0F, cr, cg, cb, 255);
            RenderHooks.vertexColor(vc, mat, c1 * ring1, 0F, s1 * ring1, ir, ig, ib, 255);

            // ring1 -> ring2 (bulge)
            float x10 = c0 * ring1, z10 = s0 * ring1;
            float x11 = c1 * ring1, z11 = s1 * ring1;
            float x20 = c0 * ring2, z20 = s0 * ring2;
            float x21 = c1 * ring2, z21 = s1 * ring2;
            RenderHooks.vertexColor(vc, mat, x10, 0F, z10, ir, ig, ib, 255);
            RenderHooks.vertexColor(vc, mat, x20, ringDist, z20, ir, ig, ib, ringAlpha);
            RenderHooks.vertexColor(vc, mat, x21, ringDist, z21, ir, ig, ib, ringAlpha);
            RenderHooks.vertexColor(vc, mat, x10, 0F, z10, ir, ig, ib, 255);
            RenderHooks.vertexColor(vc, mat, x21, ringDist, z21, ir, ig, ib, ringAlpha);
            RenderHooks.vertexColor(vc, mat, x11, 0F, z11, ir, ig, ib, 255);

            // ring2 -> ring3 (taper to transparent tip)
            float x30 = c0 * ring3, z30 = s0 * ring3;
            float x31 = c1 * ring3, z31 = s1 * ring3;
            RenderHooks.vertexColor(vc, mat, x20, ringDist, z20, ir, ig, ib, ringAlpha);
            RenderHooks.vertexColor(vc, mat, x30, endDist, z30, ir, ig, ib, 0);
            RenderHooks.vertexColor(vc, mat, x31, endDist, z31, ir, ig, ib, 0);
            RenderHooks.vertexColor(vc, mat, x20, ringDist, z20, ir, ig, ib, ringAlpha);
            RenderHooks.vertexColor(vc, mat, x31, endDist, z31, ir, ig, ib, 0);
            RenderHooks.vertexColor(vc, mat, x21, ringDist, z21, ir, ig, ib, ringAlpha);
        }
        pose.popPose();
    }
}

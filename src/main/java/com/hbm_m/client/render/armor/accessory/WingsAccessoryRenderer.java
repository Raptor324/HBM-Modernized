package com.hbm_m.client.render.armor.accessory;

import com.hbm_m.api.space.SpaceApi;
import com.hbm_m.client.render.armor.ArmorAccessoryRenderer;
import com.hbm_m.client.render.armor.ArmorObjModel;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.client.render.armor.PlayerAccessoryRenderer;
import com.hbm_m.main.MainRegistry;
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
 * Original {@code ModelArmorWings} (+ NTM-Space E11 {@code isPassenger} wing-relax fork).
 */
public final class WingsAccessoryRenderer implements ArmorAccessoryRenderer, PlayerAccessoryRenderer {

    private static final float PX = HumanoidBoneTransforms.PX;
    private static final ResourceLocation OBJ_WINGS_MURK =
            ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "models/armor/murk.obj");

    private final boolean limp;
    private final ResourceLocation texture;

    public WingsAccessoryRenderer(boolean limp, ResourceLocation texture) {
        this.limp = limp;
        this.texture = texture;
    }

    @Override
    public boolean requiresModStack() {
        return false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       LivingEntity entity, HumanoidModel<?> parentModel,
                       EquipmentSlot slot, ItemStack stack, float partialTick) {
        draw(pose, buffer, light, entity, parentModel, partialTick);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light,
                       Player player, HumanoidModel<?> parentModel, float partialTick) {
        draw(pose, buffer, light, player, parentModel, partialTick);
    }

    private void draw(PoseStack pose, MultiBufferSource buffer, int light,
                      LivingEntity entity, HumanoidModel<?> parentModel, float partialTick) {
        ArmorObjModel model = ArmorObjModel.get(OBJ_WINGS_MURK);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutout(texture));

        double px = 0.0625D;
        double ticks = entity.tickCount + partialTick;
        double rot = Math.sin(ticks * 0.2D) * 20.0D;
        double rot2 = Math.sin(ticks * 0.2D - Math.PI * 0.5D) * 50.0D + 30.0D;

        int pivotSideOffset = 1;
        int pivotFrontOffset = 5;
        int pivotZOffset = 3;
        int tipSideOffset = 16;
        int tipZOffset = 2;
        float inwardAngle = 10.0F;

        // E11 (fork, space-addon only): wings relax when riding as well (relaxWings = onGround || ridingEntity)
        boolean relaxWings = entity.onGround() || (SpaceApi.forkActive() && entity.isPassenger());

        if (!limp && relaxWings) {
            rot = 20.0D;
            rot2 = 160.0D;
        }

        if (limp) {
            if (relaxWings) {
                rot = 30.0D;
                rot2 = -30.0D;
            } else if (entity.getDeltaMovement().y < -0.1D) {
                rot = 0.0D;
                rot2 = 10.0D;
            } else {
                rot = 30.0D;
                rot2 = 20.0D;
            }
        }

        pose.pushPose();
        HumanoidBoneTransforms.applyBody(pose, parentModel, false);
        pose.translate(0.0D, -2.0D * px, 0.0D);

        // Left wing
        pose.pushPose();
        HumanoidBoneTransforms.rotateYDeg(pose, -inwardAngle);
        pose.translate(pivotSideOffset * px, pivotFrontOffset * px, pivotZOffset * px);
        HumanoidBoneTransforms.rotateYDeg(pose, (float) (rot * 0.5D));
        HumanoidBoneTransforms.rotateZDeg(pose, (float) (rot + 5.0D));
        HumanoidBoneTransforms.rotateXDeg(pose, 45.0F);
        pose.translate(-pivotSideOffset * px, -pivotFrontOffset * px, -pivotZOffset * px);
        pose.translate(pivotSideOffset * px, pivotFrontOffset * px, pivotZOffset * px);
        HumanoidBoneTransforms.rotateZDeg(pose, (float) rot);
        pose.translate(-pivotSideOffset * px, -pivotFrontOffset * px, -pivotZOffset * px);
        renderScaledPart(model, "LeftBase", pose, vc, light);
        pose.translate(tipSideOffset * px, pivotFrontOffset * px, tipZOffset * px);
        HumanoidBoneTransforms.rotateYDeg(pose, (float) rot2);
        HumanoidBoneTransforms.rotateZDeg(pose, (float) (rot2 * 0.25D + 5.0D));
        pose.translate(-tipSideOffset * px, -pivotFrontOffset * px, -tipZOffset * px);
        renderScaledPart(model, "LeftTip", pose, vc, light);
        pose.popPose();

        // Right wing
        pose.pushPose();
        HumanoidBoneTransforms.rotateYDeg(pose, inwardAngle);
        pose.translate(-pivotSideOffset * px, pivotFrontOffset * px, pivotZOffset * px);
        HumanoidBoneTransforms.rotateYDeg(pose, (float) (-rot * 0.5D));
        HumanoidBoneTransforms.rotateZDeg(pose, (float) (-rot - 5.0D));
        HumanoidBoneTransforms.rotateXDeg(pose, 45.0F);
        pose.translate(pivotSideOffset * px, -pivotFrontOffset * px, -pivotZOffset * px);
        pose.translate(-pivotSideOffset * px, pivotFrontOffset * px, pivotZOffset * px);
        HumanoidBoneTransforms.rotateZDeg(pose, (float) -rot);
        pose.translate(pivotSideOffset * px, -pivotFrontOffset * px, -pivotZOffset * px);
        renderScaledPart(model, "RightBase", pose, vc, light);
        pose.translate(-tipSideOffset * px, pivotFrontOffset * px, tipZOffset * px);
        HumanoidBoneTransforms.rotateYDeg(pose, (float) -rot2);
        HumanoidBoneTransforms.rotateZDeg(pose, (float) (-rot2 * 0.25D - 5.0D));
        pose.translate(tipSideOffset * px, -pivotFrontOffset * px, -tipZOffset * px);
        renderScaledPart(model, "RightTip", pose, vc, light);
        pose.popPose();

        pose.popPose();
    }

    private static void renderScaledPart(ArmorObjModel model, String name, PoseStack pose, VertexConsumer vc, int light) {
        pose.pushPose();
        pose.scale(PX, PX, PX);
        model.renderPart(name, pose, vc, light, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }
}

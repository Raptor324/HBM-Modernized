package com.hbm_m.client.render.armor.accessory;

import com.hbm_m.client.render.armor.ArmorAccessoryRenderer;
import com.hbm_m.client.render.armor.HumanoidBoneTransforms;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Original {@code ModelCloak} with smooth {@code partialTick} interpolation, proper crouch offset,
 * and invisibility guard. Uses an explicit texture {@link ResourceLocation} without coupling to
 * {@code ArmorModel} or version-specific player fields (all delegated to {@link RenderHooks}).
 */
public final class CloakAccessoryRenderer implements ArmorAccessoryRenderer {

    private final ResourceLocation texture;

    public CloakAccessoryRenderer(ResourceLocation texture) {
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
        renderCloak(pose, buffer, light, entity, parentModel, texture, partialTick);
    }

    /** Shared cloak render entry point for both worn cape items and custom player capes. */
    public static void renderCloak(PoseStack pose, MultiBufferSource buffer, int light,
                                   LivingEntity entity, HumanoidModel<?> parentModel,
                                   ResourceLocation texture, float partialTick) {
        if (entity.isInvisible()
                || !(entity instanceof AbstractClientPlayer player)
                || !(parentModel instanceof PlayerModel<?> playerModel)) {
            return;
        }

        pose.pushPose();
        RenderHooks.translateCloakBase(pose, player);
        double dx = RenderHooks.getInterpolatedCloakX(player, partialTick) - Mth.lerp(partialTick, player.xo, player.getX());
        double dy = RenderHooks.getInterpolatedCloakY(player, partialTick) - Mth.lerp(partialTick, player.yo, player.getY());
        double dz = RenderHooks.getInterpolatedCloakZ(player, partialTick) - Mth.lerp(partialTick, player.zo, player.getZ());
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        double sin = Mth.sin(bodyYaw * ((float) Math.PI / 180.0F));
        double cos = -Mth.cos(bodyYaw * ((float) Math.PI / 180.0F));

        float pitch = Mth.clamp((float) dy * 10.0F, -6.0F, 32.0F);
        float forward = Math.max(0.0F, (float) (dx * sin + dz * cos) * 100.0F);
        float side = (float) (dx * cos - dz * sin) * 100.0F;

        float bob = RenderHooks.getInterpolatedPlayerBob(player, partialTick);
        float walkDist = RenderHooks.getInterpolatedWalkDist(player, partialTick);
        pitch += Mth.sin(walkDist * 6.0F) * 32.0F * bob;
        if (player.isCrouching()) {
            pitch += 25.0F;
        }

        HumanoidBoneTransforms.rotateXDeg(pose, 6.0F + forward / 2.0F + pitch);
        HumanoidBoneTransforms.rotateZDeg(pose, side / 2.0F);
        HumanoidBoneTransforms.rotateYDeg(pose, 180.0F - side / 2.0F);
        RenderHooks.renderPlayerCloak(playerModel, pose, buffer.getBuffer(RenderType.entitySolid(texture)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}

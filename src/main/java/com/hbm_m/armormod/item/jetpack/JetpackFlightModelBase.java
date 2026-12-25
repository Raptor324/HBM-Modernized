package com.hbm_m.armormod.item.jetpack;

import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.util.Vec3NT;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackFlightModelBase}. */
public abstract class JetpackFlightModelBase {

    public abstract boolean handleFlight(Level world, Player player, ItemStack stack, boolean hasFuel, boolean powered, double thrusterSpeed, double fuelSpeed);

    public void hoverBrake(Player player) {
        if (!player.isShiftKeyDown() || player.getDeltaMovement().y < -0.3) {
            Vec3 m = player.getDeltaMovement();
            double my = m.y;
            if (my < -1) my += 0.2D;
            else if (my < -0.1) my += 0.1D;
            else if (my < 0) my = 0;

            double mx = m.x;
            double mz = m.z;
            if (my == 0) {
                Vec3NT heading = new Vec3NT(-player.zza, 0, player.xxa).rotateAroundYDeg(-player.getYRot() + 90);
                mx += heading.xCoord * 0.05;
                mz += heading.zCoord * 0.05;
            }
            player.setDeltaMovement(mx, my, mz);
        }
    }

    public void wingedGlide(Player player) {
        if (player.onGround() || player.getAbilities().flying) return;

        Vec3 vel = player.getDeltaMovement();
        Vec3NT heading = new Vec3NT(0, 1, 0).rotateAroundZDeg(-player.getXRot() - 90).rotateAroundYDeg(-player.getYRot() + 90);

        double velocity = vel.length();
        double glide = Mth.clamp((velocity - 0.2D) / 2D, 0D, 1D);
        double speedLimit = Math.max(heading.yCoord, 0);

        double mx = vel.x * (1D - glide) + heading.xCoord * velocity * glide;
        double my = vel.y * (1D - glide) + heading.yCoord * velocity * glide;
        double mz = vel.z * (1D - glide) + heading.zCoord * velocity * glide;

        mx /= 0.925D;
        my /= 0.95D + speedLimit * 0.15D;
        mz /= 0.925D;

        player.setDeltaMovement(mx, my, mz);
        HbmPlayerProps.getData(player).wasFlying = true;
    }

    public void handleRotationRendering(Player player, PoseStack poseStack, float partialTick) {
    }

    public void wingedGlideRendering(Player player, PoseStack poseStack, float partialTick) {
        float pitch = (float) (JetpackGuns.getPitch(player, partialTick) - 90D);
        float playerYaw = player.getYRot();
        float vOffset = -1F;

        poseStack.translate(0F, vOffset, 0F);
        poseStack.mulPose(Axis.YN.rotationDegrees(playerYaw));
        poseStack.mulPose(Axis.XN.rotationDegrees(pitch));
        poseStack.mulPose(Axis.YP.rotationDegrees(playerYaw));
        poseStack.translate(0F, -vOffset, 0F);
    }
}

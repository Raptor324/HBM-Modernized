package com.hbm_m.client.compat.sbw;

import com.atsuishio.superbwarfare.event.ClientEventHandler;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Client-only helper for checking whether the local player is driving a BRDM-2
 * and whether turret rotation/aiming should be active (holding RMB or in 3rd person).
 */
public final class Brdm2ClientHelper {

    private Brdm2ClientHelper() { }

    public static boolean isLocalDriver(Entity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && vehicle.getFirstPassenger() == mc.player;
    }

    public static boolean isLocalAimActive() {
        Minecraft mc = Minecraft.getInstance();
        return ClientEventHandler.zoomVehicle || mc.options.getCameraType() != CameraType.FIRST_PERSON;
    }

    public static float getMainCameraYaw() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
    }

    public static float getBrdmCameraRoll(float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.getCameraType() != CameraType.FIRST_PERSON
                || ClientEventHandler.zoomVehicle) {
            return 0.0F;
        }
        if (mc.player.getVehicle() instanceof com.hbm_m.compat.sbw.Brdm2Entity brdm) {
            return brdm.getFirstPersonCameraRoll(mc.player, partialTicks);
        }
        return 0.0F;
    }

    public static void applyBrdmPassengerPoseTransform(Entity vehicle, Entity passenger, float partialTicks,
                                                       com.mojang.blaze3d.vertex.PoseStack ps) {
        if (!(vehicle instanceof com.hbm_m.compat.sbw.Brdm2Entity brdm) || brdm.isWreck()) {
            return;
        }
        float heave = brdm.getSmoothSuspHeave(partialTicks);
        float pitch = brdm.getSmoothSuspPitch(partialTicks);
        float roll = brdm.getSmoothSuspRoll(partialTicks);
        if (Math.abs(heave) < 0.0005F && Math.abs(pitch) < 0.01F && Math.abs(roll) < 0.01F) {
            return;
        }
        float yaw = vehicle.getViewYRot(partialTicks);
        float pivX = (float) (net.minecraft.util.Mth.lerp(partialTicks, vehicle.xo, vehicle.getX())
                - net.minecraft.util.Mth.lerp(partialTicks, passenger.xo, passenger.getX()));
        float pivY = (float) (net.minecraft.util.Mth.lerp(partialTicks, vehicle.yo, vehicle.getY())
                + 0.65F * Brdm2NucleusRenderer.MODEL_SCALE
                - net.minecraft.util.Mth.lerp(partialTicks, passenger.yo, passenger.getY()));
        float pivZ = (float) (net.minecraft.util.Mth.lerp(partialTicks, vehicle.zo, vehicle.getZ())
                - net.minecraft.util.Mth.lerp(partialTicks, passenger.zo, passenger.getZ()));

        ps.translate(0.0F, heave * Brdm2NucleusRenderer.MODEL_SCALE, 0.0F);
        ps.translate(pivX, pivY, pivZ);
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw));
        ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(pitch));
        ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(roll));
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(yaw));
        ps.translate(-pivX, -pivY, -pivZ);
    }
}

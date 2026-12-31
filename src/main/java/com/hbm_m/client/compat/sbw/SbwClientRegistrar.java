package com.hbm_m.client.compat.sbw;

import com.hbm_m.compat.sbw.SbwEntityRegistrar;

import dev.architectury.registry.client.level.entity.EntityRendererRegistry;

public final class SbwClientRegistrar {

    private SbwClientRegistrar() { }

    public static void register() {
        if (SbwEntityRegistrar.BRDM2 != null) {
            EntityRendererRegistry.register(SbwEntityRegistrar.BRDM2, Brdm2NucleusRenderer::new);
        }
    }

    public static void renderBrdmFuelHud(net.minecraft.client.gui.GuiGraphics guiGraphics, int width, int height) {
        Brdm2FuelHudOverlay.render(guiGraphics, width, height);
    }

    public static int getBrdmPassengerHudLift() {
        return Brdm2FuelHudOverlay.getPassengerHudLift();
    }

    public static float getBrdmCameraRoll(float partialTicks) {
        return Brdm2ClientHelper.getBrdmCameraRoll(partialTicks);
    }

    public static void applyBrdmPassengerPoseTransform(net.minecraft.world.entity.Entity vehicle,
                                                       net.minecraft.world.entity.Entity passenger,
                                                       float partialTicks,
                                                       com.mojang.blaze3d.vertex.PoseStack ps) {
        Brdm2ClientHelper.applyBrdmPassengerPoseTransform(vehicle, passenger, partialTicks, ps);
    }
}

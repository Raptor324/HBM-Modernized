package com.hbm_m.armormod.item.jetpack;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 1:1 port of {@code com.hbm.items.armor.jetpack.JetpackFlightModelGlide}. */
public class JetpackFlightModelGlide extends JetpackFlightModelBase {

    public static final JetpackFlightModelGlide INSTANCE = new JetpackFlightModelGlide();

    @Override
    public boolean handleFlight(Level world, Player player, ItemStack stack, boolean hasFuel, boolean powered, double thrusterSpeed, double fuelSpeed) {
        this.wingedGlide(player);
        return false;
    }

    @Override
    public void handleRotationRendering(Player player, PoseStack poseStack, float partialTick) {
        this.wingedGlideRendering(player, poseStack, partialTick);
    }
}

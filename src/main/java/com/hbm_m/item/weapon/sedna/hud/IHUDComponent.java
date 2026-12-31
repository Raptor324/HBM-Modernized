package com.hbm_m.item.weapon.sedna.hud;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 {@code IHUDComponent}. Rendering runs client-side in the hotbar overlay; {@code gui} is a
 * {@code net.minecraft.client.gui.GuiGraphics} (typed as Object so weapon configs do not load
 * client classes on the server).
 */
public interface IHUDComponent {

    int getComponentHeight(Player player, ItemStack stack);

    void renderHUDComponent(Object gui, Player player, ItemStack stack, int bottomOffset, int gunIndex);
}

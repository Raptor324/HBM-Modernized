package com.hbm_m.item;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 1:1 {@code com.hbm.items.ICustomizable}: items that can be customized via {@code /ntmcustomize}. */
public interface ICustomizable {

    void customize(Player player, ItemStack stack, String... args);
}

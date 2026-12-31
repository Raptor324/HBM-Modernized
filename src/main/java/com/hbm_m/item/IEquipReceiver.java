package com.hbm_m.item;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 1:1 {@code IEquipReceiver}: called server-side when the player equips the item in hand. */
public interface IEquipReceiver {

    void onEquip(Player player, ItemStack stack);
}

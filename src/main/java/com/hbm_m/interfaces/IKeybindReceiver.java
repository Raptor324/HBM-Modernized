package com.hbm_m.interfaces;

import com.hbm_m.handler.EnumKeybind;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 1:1 {@code com.hbm.items.IKeybindReceiver}: held items that respond to HBM keybinds. */
public interface IKeybindReceiver {

    boolean canHandleKeybind(Player player, ItemStack stack, EnumKeybind keybind);

    void handleKeybind(Player player, ItemStack stack, EnumKeybind keybind, boolean state);

    default void handleKeybindClient(Player player, ItemStack stack, EnumKeybind keybind, boolean state) { }
}

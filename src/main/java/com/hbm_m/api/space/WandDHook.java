package com.hbm_m.api.space;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Space API: debug wand {@code wand_d}. NTM Space completely replaces {@code ItemWandD} (Master: build crane structure
 * {@code crane_mod.nbt}; Space: dimension teleporter + atmosphere debugger + "Destroy Sun"). Without an addon
 * ({@link #DEFAULT}), HBM/Master behavior remains unchanged.
 *
 * <p>When {@link #active()} == true, the addon takes over {@code onItemRightClick} (server-side; the client returns
 * immediately as in the original) and {@code addInformation}. Set via {@link SpaceApi#setWandDHook(WandDHook)}.
 */
public interface WandDHook {

    /** HBM-/Master-Verhalten. */
    WandDHook DEFAULT = new WandDHook() { };

    /** true = Space {@code ItemWandD} replaces HBM behavior (right-click + tooltip). */
    default boolean active() {
        return false;
    }

    /** Right-click, server-only and only when {@link #active()} (original Space {@code onItemRightClick}). */
    default InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand, ItemStack stack) {
        return InteractionResultHolder.pass(stack);
    }

    /** Tooltip, only when {@link #active()} (original Space {@code addInformation}). */
    default void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> list) { }
}

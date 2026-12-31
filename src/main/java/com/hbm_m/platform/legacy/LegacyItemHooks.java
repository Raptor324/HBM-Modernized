package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * [26.x] Legacy {@code Item} hooks (1.21.1) whose signatures changed.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on {@code Item};
 * at runtime, {@link com.hbm_m.platform.legacy.mixin.ItemLegacyHooksMixin} attaches it and calls the legacy
 * {@code appendHoverText(..., List, ...)} at the end of the new one ({@code TooltipDisplay}, {@code Consumer}).
 */
public interface LegacyItemHooks {

	default void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
	}

	/**
	 * Legacy signature with slot index and "selected" flag. In 26.x, {@code inventoryTick} only runs server-side
	 * and only knows the {@code EquipmentSlot}; the mixin reconstructs the index from the player inventory
	 * (stack object identity), or {@code -1} otherwise.
	 */
	default void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
	}

	/**
	 * Stack-dependent translation key (1.21.1). In 26.x, {@code getDescriptionId()} is final and takes no stack;
	 * the mixin uses this key in {@code getName(stack)} when it differs from the default.
	 */
	default String getDescriptionId(ItemStack stack) {
		return ((Item) (Object) this).getDescriptionId();
	}

	/**
	 * Per-stack crafting remainder (NeoForge 1.21.1). The mixin delegates NeoForge's {@code getCraftingRemainder(ItemInstance)}
	 * here; the default is the item's fixed remainder ({@code Item#getCraftingRemainder()}).
	 */
	default ItemStack getCraftingRemainingItem(ItemStack stack) {
		net.minecraft.world.item.ItemStackTemplate template = ((Item) (Object) this).getCraftingRemainder();
		return template == null ? ItemStack.EMPTY : template.create();
	}

	default boolean hasCraftingRemainingItem(ItemStack stack) {
		return !getCraftingRemainingItem(stack).isEmpty();
	}

	/** Vanilla 1.21.1: the remainder item without stack. */
	default Item getCraftingRemainingItem() {
		net.minecraft.world.item.ItemStackTemplate template = ((Item) (Object) this).getCraftingRemainder();
		return template == null ? null : template.item().value();
	}

	default boolean hasCraftingRemainingItem() {
		return ((Item) (Object) this).getCraftingRemainder() != null;
	}

	/**
	 * {@code boolean hurtEnemy(stack, target, attacker)} from 1.21.1 ({@code void} in 26.x). Legacy overrides are
	 * renamed to this via rule {@code mc26_hurt_enemy}; {@code ItemLegacyHooksMixin} calls them from {@code Item#hurtEnemy}.
	 */
	default boolean hurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity target,
			net.minecraft.world.entity.LivingEntity attacker) {
		return false;
	}
}

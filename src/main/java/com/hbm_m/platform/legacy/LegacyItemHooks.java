package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * [26.x] Alte {@code Item}-Hooks (1.21.1), deren Signatur sich geändert hat.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf {@code Item};
 * zur Laufzeit hängt es {@link com.hbm_m.platform.legacy.mixin.ItemLegacyHooksMixin} an, das die alte
 * {@code appendHoverText(..., List, ...)} am Ende der neuen ({@code TooltipDisplay}, {@code Consumer}) aufruft.
 */
public interface LegacyItemHooks {

	default void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
	}

	/**
	 * Alte Signatur mit Slot-Index und „ausgewählt“-Flag. In 26.x läuft {@code inventoryTick} nur noch serverseitig
	 * und kennt nur den {@code EquipmentSlot}; den Index rekonstruiert das Mixin über das Spieler-Inventar
	 * (Objekt-Identität des Stacks), sonst {@code -1}.
	 */
	default void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
	}

	/**
	 * Stack-abhängiger Übersetzungsschlüssel (1.21.1). In 26.x ist {@code getDescriptionId()} final und ohne Stack;
	 * das Mixin nutzt diesen Schlüssel in {@code getName(stack)}, wenn er vom Standard abweicht.
	 */
	default String getDescriptionId(ItemStack stack) {
		return ((Item) (Object) this).getDescriptionId();
	}

	/**
	 * Crafting-Rest pro Stack (NeoForge 1.21.1). Das Mixin leitet NeoForges {@code getCraftingRemainder(ItemInstance)}
	 * hierher; der Standard ist der feste Rest des Items ({@code Item#getCraftingRemainder()}).
	 */
	default ItemStack getCraftingRemainingItem(ItemStack stack) {
		net.minecraft.world.item.ItemStackTemplate template = ((Item) (Object) this).getCraftingRemainder();
		return template == null ? ItemStack.EMPTY : template.create();
	}

	default boolean hasCraftingRemainingItem(ItemStack stack) {
		return !getCraftingRemainingItem(stack).isEmpty();
	}

	/** Vanilla 1.21.1: das Rest-Item ohne Stack. */
	default Item getCraftingRemainingItem() {
		net.minecraft.world.item.ItemStackTemplate template = ((Item) (Object) this).getCraftingRemainder();
		return template == null ? null : template.item().value();
	}

	default boolean hasCraftingRemainingItem() {
		return ((Item) (Object) this).getCraftingRemainder() != null;
	}

	/**
	 * {@code boolean hurtEnemy(stack, target, attacker)} aus 1.21.1 (in 26.x {@code void}). Die alten Overrides werden
	 * per Regel {@code mc26_hurt_enemy} hierauf umbenannt; {@code ItemLegacyHooksMixin} ruft sie aus {@code Item#hurtEnemy}.
	 */
	default boolean hbm_mHurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity target,
			net.minecraft.world.entity.LivingEntity attacker) {
		return false;
	}
}

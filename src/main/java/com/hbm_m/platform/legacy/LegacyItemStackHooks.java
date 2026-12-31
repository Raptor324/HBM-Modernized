package com.hbm_m.platform.legacy;

import java.util.stream.Stream;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code ItemStack#getCraftingRemainingItem()}/{@code hasCraftingRemainingItem()} from NeoForge 1.21.1, via
 * the item's {@link LegacyItemHooks}. Interface injection on {@code ItemStack} + {@code ItemStackLegacyHooksMixin}.
 */
public interface LegacyItemStackHooks {

	private ItemStack hbm_m$self() {
		return (ItemStack) (Object) this;
	}

	default ItemStack getCraftingRemainingItem() {
		ItemStack self = hbm_m$self();
		return ((LegacyItemHooks) self.getItem()).getCraftingRemainingItem(self);
	}

	default boolean hasCraftingRemainingItem() {
		ItemStack self = hbm_m$self();
		return ((LegacyItemHooks) self.getItem()).hasCraftingRemainingItem(self);
	}

	/** {@code ItemStack#getTags()} aus 1.21.1. */
	default Stream<TagKey<Item>> getTags() {
		return hbm_m$self().typeHolder().tags();
	}
}

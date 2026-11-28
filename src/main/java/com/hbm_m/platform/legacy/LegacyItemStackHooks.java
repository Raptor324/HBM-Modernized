package com.hbm_m.platform.legacy;

import java.util.stream.Stream;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code ItemStack#getCraftingRemainingItem()}/{@code hasCraftingRemainingItem()} aus NeoForge 1.21.1, über
 * {@link LegacyItemHooks} des Items. Interface-Injection auf {@code ItemStack} + {@code ItemStackLegacyHooksMixin}.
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

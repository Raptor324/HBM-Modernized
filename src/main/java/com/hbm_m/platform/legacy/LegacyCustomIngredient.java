package com.hbm_m.platform.legacy;

import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code ICustomIngredient} with {@code getItems()} (ItemStacks, 1.21.1). In 26.x, the interface
 * requires {@code items()} as a {@code Holder<Item>} stream; derived here from {@link #getItems()}. Rule {@code mc26_custom_ingredient}.
 */
// Space in supertype: otherwise our own rule (implements ICustomIngredient) would match the name.
public interface LegacyCustomIngredient extends net.neoforged.neoforge.common.crafting. ICustomIngredient {

	Stream<ItemStack> getItems();

	@Override
	default Stream<Holder<Item>> items() {
		return getItems().map(ItemStack::typeHolder).distinct();
	}
}

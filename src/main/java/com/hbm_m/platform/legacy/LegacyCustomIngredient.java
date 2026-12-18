package com.hbm_m.platform.legacy;

import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code ICustomIngredient} mit {@code getItems()} (ItemStacks, 1.21.1). In 26.x verlangt das Interface
 * {@code items()} als {@code Holder<Item>}-Stream; hier aus {@link #getItems()} abgeleitet. Regel {@code mc26_custom_ingredient}.
 */
// Leerzeichen im Supertyp: sonst träfe die eigene Regel (implements ICustomIngredient) den Namen.
public interface LegacyCustomIngredient extends net.neoforged.neoforge.common.crafting. ICustomIngredient {

	Stream<ItemStack> getItems();

	@Override
	default Stream<Holder<Item>> items() {
		return getItems().map(ItemStack::typeHolder).distinct();
	}
}

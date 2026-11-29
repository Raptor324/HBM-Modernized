package com.hbm_m.platform.legacy;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * [26.x] {@code Ingredient#getItems()} aus 1.21.1 (Array der passenden Stacks). 26.x liefert {@code items()} als Stream
 * von Holdern. Interface-Injection auf {@code Ingredient} + {@code IngredientLegacyHooksMixin}.
 */
public interface LegacyIngredientHooks {

	default ItemStack[] getItems() {
		return ((Ingredient) (Object) this).items().map(ItemStack::new).toArray(ItemStack[]::new);
	}
}

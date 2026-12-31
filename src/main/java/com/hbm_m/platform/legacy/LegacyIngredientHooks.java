package com.hbm_m.platform.legacy;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * [26.x] {@code Ingredient#getItems()} from 1.21.1 (array of matching stacks). 26.x provides {@code items()} as a stream
 * of holders. Interface injection on {@code Ingredient} + {@code IngredientLegacyHooksMixin}.
 */
public interface LegacyIngredientHooks {

	default ItemStack[] getItems() {
		return ((Ingredient) (Object) this).items().map(ItemStack::new).toArray(ItemStack[]::new);
	}
}

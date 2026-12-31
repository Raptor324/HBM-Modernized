package com.hbm_m.platform.legacy.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code getResultItem(HolderLookup.Provider)} from 1.21.1 for {@code SingleItemRecipe} (furnace, stonecutter …).
 * In 26.x, the result is a protected {@code ItemStackTemplate}; the mixin {@code SingleItemRecipeLegacyHooksMixin}
 * overrides the method. Interface injection on {@code SingleItemRecipe}.
 */
public interface LegacySingleItemRecipeHooks {

	default ItemStack getResultItem(HolderLookup.Provider registries) {
		return ItemStack.EMPTY;
	}

	/** {@code Recipe#getIngredients()} from 1.21.1: the single ingredient of the recipe. */
	default net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> getIngredients() {
		net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> list = net.minecraft.core.NonNullList.create();
		list.add(((net.minecraft.world.item.crafting.SingleItemRecipe) (Object) this).input());
		return list;
	}
}

package com.hbm_m.platform.legacy.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code getResultItem(HolderLookup.Provider)} aus 1.21.1 für {@code SingleItemRecipe} (Ofen, Steinsäge …).
 * In 26.x ist das Ergebnis ein geschütztes {@code ItemStackTemplate}; der Mixin {@code SingleItemRecipeLegacyHooksMixin}
 * überschreibt die Methode. Interface-Injection auf {@code SingleItemRecipe}.
 */
public interface LegacySingleItemRecipeHooks {

	default ItemStack getResultItem(HolderLookup.Provider registries) {
		return ItemStack.EMPTY;
	}

	/** {@code Recipe#getIngredients()} aus 1.21.1: die eine Zutat des Rezepts. */
	default net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> getIngredients() {
		net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> list = net.minecraft.core.NonNullList.create();
		list.add(((net.minecraft.world.item.crafting.SingleItemRecipe) (Object) this).input());
		return list;
	}
}

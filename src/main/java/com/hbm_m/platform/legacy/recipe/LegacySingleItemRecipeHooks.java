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
}

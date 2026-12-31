package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.hbm_m.platform.legacy.recipe.LegacySingleItemRecipeHooks;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.SingleItemRecipe;

/** [26.x] Implements {@link LegacySingleItemRecipeHooks#getResultItem} via the protected {@code result()}. */
@Mixin(SingleItemRecipe.class)
public abstract class SingleItemRecipeLegacyHooksMixin implements LegacySingleItemRecipeHooks {

	@Shadow
	protected abstract ItemStackTemplate result();

	@Override
	public ItemStack getResultItem(HolderLookup.Provider registries) {
		return result().create();
	}
}

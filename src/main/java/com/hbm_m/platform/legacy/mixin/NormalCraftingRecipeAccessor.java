package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.NormalCraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;

/** [26.x] Zugriff auf die Rezept-Metadaten, um ein {@code ShapedRecipe} in eine Unterklasse zu kopieren ({@code ContainerUpgradeRecipe}). */
@Mixin(NormalCraftingRecipe.class)
public interface NormalCraftingRecipeAccessor {

	@Accessor("commonInfo")
	Recipe.CommonInfo hbm_m$commonInfo();

	@Accessor("bookInfo")
	CraftingRecipe.CraftingBookInfo hbm_m$bookInfo();
}

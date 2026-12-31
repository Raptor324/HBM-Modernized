package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** [26.x] Accesses the result of a {@code ShapedRecipe} (private {@code ItemStackTemplate}). */
@Mixin(ShapedRecipe.class)
public interface ShapedRecipeAccessor {

	@Accessor("result")
	ItemStackTemplate hbm_m$result();
}

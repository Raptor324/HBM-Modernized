package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyIngredientHooks;

import net.minecraft.world.item.crafting.Ingredient;

/** [26.x] Attaches {@link LegacyIngredientHooks} to {@code Ingredient} (counterpart to interface injection). */
@Mixin(Ingredient.class)
public abstract class IngredientLegacyHooksMixin implements LegacyIngredientHooks {
}

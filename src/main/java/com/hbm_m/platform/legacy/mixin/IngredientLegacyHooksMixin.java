package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyIngredientHooks;

import net.minecraft.world.item.crafting.Ingredient;

/** [26.x] Hängt {@link LegacyIngredientHooks} an {@code Ingredient} (Gegenstück zur Interface-Injection). */
@Mixin(Ingredient.class)
public abstract class IngredientLegacyHooksMixin implements LegacyIngredientHooks {
}

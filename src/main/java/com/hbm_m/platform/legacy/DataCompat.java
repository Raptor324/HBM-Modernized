package com.hbm_m.platform.legacy;

import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * [26.x] Old data APIs (1.21.1) that no longer exist in 26.x.
 *
 * <p>Stonecutter rewrites {@code tag.getUUID("k")} to {@code DataCompat.getUUID(tag, "k")} and
 * {@code ingredient.getItems()} to {@code DataCompat.getItems(ingredient)} (rules {@code mc26_nbt_uuid},
 * {@code mc26_ingredient_items}). Method names must match the old names, otherwise the reverse
 * rule does not apply.
 */
public final class DataCompat {

	private DataCompat() {}

	/** Same as 1.21.1: unknown key returns the zero UUID. */
	public static UUID getUUID(CompoundTag tag, String key) {
		return tag.read(key, UUIDUtil.CODEC).orElse(new UUID(0L, 0L));
	}

	public static boolean hasUUID(CompoundTag tag, String key) {
		return tag.read(key, UUIDUtil.CODEC).isPresent();
	}

	public static void putUUID(CompoundTag tag, String key, UUID value) {
		tag.store(key, UUIDUtil.CODEC, value);
	}

	/** Wie 1.21.1 {@code Ingredient#getItems()}: ein Stack pro passendem Item. */
	public static ItemStack[] getItems(Ingredient ingredient) {
		return ingredient.items().map(ItemStack::new).toArray(ItemStack[]::new);
	}

	/** {@code Recipe#getIngredients()} from 1.21.1: mod recipes return their list, otherwise the placement ingredients. */
	public static java.util.List<Ingredient> ingredientsOf(net.minecraft.world.item.crafting.Recipe<?> recipe) {
		if (recipe instanceof com.hbm_m.platform.recipe.PlatformRecipe platform) return platform.getIngredients();
		return recipe.placementInfo().ingredients();
	}

	/** {@code Recipe#getGroup()} from 1.21.1 ({@code PlatformRecipe} keeps its own groups, e.g. plasma forge). */
	public static String groupOf(net.minecraft.world.item.crafting.Recipe<?> recipe) {
		if (recipe instanceof com.hbm_m.platform.recipe.PlatformRecipe platform) return platform.getGroup();
		return recipe.group();
	}
}

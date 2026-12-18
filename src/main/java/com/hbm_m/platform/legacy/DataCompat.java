package com.hbm_m.platform.legacy;

import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * [26.x] Alte Daten-APIs (1.21.1), die es in 26.x nicht mehr gibt.
 *
 * <p>Stonecutter schreibt {@code tag.getUUID("k")} zu {@code DataCompat.getUUID(tag, "k")} und
 * {@code ingredient.getItems()} zu {@code DataCompat.getItems(ingredient)} um (Regeln {@code mc26_nbt_uuid},
 * {@code mc26_ingredient_items}). Die Methodennamen müssen den alten Namen entsprechen, sonst greift die
 * Rückwärts-Regel nicht.
 */
public final class DataCompat {

	private DataCompat() {}

	/** Wie 1.21.1: unbekannter Schlüssel liefert die Null-UUID. */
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

	/** {@code Recipe#getIngredients()} aus 1.21.1: Mod-Rezepte liefern ihre Liste, sonst die Platzierungs-Zutaten. */
	public static java.util.List<Ingredient> ingredientsOf(net.minecraft.world.item.crafting.Recipe<?> recipe) {
		if (recipe instanceof com.hbm_m.platform.recipe.PlatformRecipe platform) return platform.getIngredients();
		return recipe.placementInfo().ingredients();
	}

	/** {@code Recipe#getGroup()} aus 1.21.1 ({@code PlatformRecipe} behält eigene Gruppen, z. B. Plasma-Schmiede). */
	public static String groupOf(net.minecraft.world.item.crafting.Recipe<?> recipe) {
		if (recipe instanceof com.hbm_m.platform.recipe.PlatformRecipe platform) return platform.getGroup();
		return recipe.group();
	}
}

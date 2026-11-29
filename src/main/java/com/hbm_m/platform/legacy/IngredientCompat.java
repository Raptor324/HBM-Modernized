package com.hbm_m.platform.legacy;

import java.util.Arrays;
import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

/**
 * [26.x] {@code Ingredient.of(...)}/{@code Ingredient.EMPTY} mit den Überladungen aus 1.21.1.
 *
 * <p>In 26.x gibt es kein leeres Ingredient mehr als Konstante und keine {@code of(TagKey)}/{@code of(ItemStack...)}.
 * Stonecutter schreibt alle {@code Ingredient.of(}/{@code Ingredient.EMPTY} hierher um (Regeln {@code mc26_ingredient_*}).
 *
 * <p>Aufrufe von Vanilla stehen hier als {@code Ingredient .of(} (Leerzeichen), damit die Regel sie nicht umschreibt.
 * Die Überladungen bilden die alten 1:1 ab; Komponenten-/NBT-Daten an Stacks werden wie in 26.x üblich ignoriert.
 */
public final class IngredientCompat {

	/** Leeres Ingredient (keine Items); {@code isEmpty()} liefert {@code true}. */
	public static final Ingredient EMPTY = Ingredient .of(HolderSet.<Item>direct());

	private IngredientCompat() {}

	public static Ingredient of() {
		return EMPTY;
	}

	public static Ingredient of(ItemLike item) {
		return Ingredient .of(item);
	}

	public static Ingredient of(ItemLike... items) {
		return Ingredient .of(items);
	}

	public static Ingredient of(ItemStack... stacks) {
		return Ingredient .of(Arrays.stream(stacks).filter(s -> !s.isEmpty()).map(ItemStack::getItem));
	}

	public static Ingredient of(TagKey<Item> tag) {
		return Ingredient .of(BuiltInRegistries.ITEM.getOrThrow(tag));
	}

	public static Ingredient of(HolderSet<Item> items) {
		return Ingredient .of(items);
	}

	/** Raster für {@code ShapedRecipePattern}: leere Felder ({@link #EMPTY} oder ohne Items) werden {@code Optional.empty()}. */
	public static java.util.List<java.util.Optional<Ingredient>> optionalList(java.util.List<Ingredient> grid) {
		java.util.List<java.util.Optional<Ingredient>> out = new java.util.ArrayList<>(grid.size());
		for (Ingredient ing : grid) {
			out.add(ing == null || ing == EMPTY || ing.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(ing));
		}
		return out;
	}

	/** Alte Varianten mit {@code Stream<ItemStack>} bzw. {@code Stream<ItemLike>}. */
	public static Ingredient of(Stream<?> values) {
		return Ingredient .of(values.map(IngredientCompat::toItem).filter(i -> i != null));
	}

	private static Item toItem(Object value) {
		if (value instanceof ItemStack stack) {
			return stack.isEmpty() ? null : stack.getItem();
		}
		if (value instanceof ItemLike like) {
			return like.asItem();
		}
		if (value instanceof Holder<?> holder && holder.value() instanceof Item item) {
			return item;
		}
		return null;
	}
}

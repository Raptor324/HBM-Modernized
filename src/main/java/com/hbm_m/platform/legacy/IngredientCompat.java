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

	/**
	 * Leeres Ingredient (keine Items); {@code isEmpty()} liefert {@code true}. {@code Ingredient.of(leer)} wirft in 26.x
	 * ("Ingredients can't be empty"); der NeoForge-Konstruktor fuer Custom-Ingredients prueft nicht und setzt
	 * {@code values = HolderSet.empty()} - mit {@code null} entsteht so ein normales, leeres Ingredient.
	 */
	public static final Ingredient EMPTY = new Ingredient((net.neoforged.neoforge.common.crafting.ICustomIngredient) null);

	private IngredientCompat() {}

	public static Ingredient of() {
		return EMPTY;
	}

	public static Ingredient of(ItemLike item) {
		return Ingredient .of(item);
	}

	public static Ingredient of(ItemLike... items) {
		return items.length == 0 ? EMPTY : Ingredient .of(items);
	}

	public static Ingredient of(ItemStack... stacks) {
		Item[] items = Arrays.stream(stacks).filter(s -> !s.isEmpty()).map(ItemStack::getItem).toArray(Item[]::new);
		return items.length == 0 ? EMPTY : Ingredient .of(items);
	}

	/**
	 * Beim Rezeptladen (26.x: Registry-Ladevorgang) sind die Item-Tags nur ueber die Registry-Ops verfuegbar,
	 * {@code BuiltInRegistries.ITEM} hat sie dann noch nicht gebunden. Fehlt ein Tag ganz, wird {@link #EMPTY}
	 * geliefert - ein einzelnes fehlendes Tag darf nicht das ganze Weltladen abbrechen.
	 */
	public static Ingredient of(TagKey<Item> tag) {
		var ops = com.hbm_m.platform.recipe.RecipeParseContext.current();
		java.util.Optional<HolderSet.Named<Item>> set = ops != null
				? ops.getter(net.minecraft.core.registries.Registries.ITEM).flatMap(getter -> getter.get(tag))
				: BuiltInRegistries.ITEM.getTag(tag);
		if (set.isPresent()) {
			return Ingredient .of(set.get());
		}
		com.hbm_m.main.MainRegistry.LOGGER.debug("Recipe ingredient references missing item tag {}", tag);
		// Nicht HolderSet.emptyNamed: das wirft bei jedem Zugriff auf den Inhalt
		return EMPTY;
	}

	public static Ingredient of(HolderSet<Item> items) {
		return items.isBound() && items.size() == 0 ? EMPTY : Ingredient .of(items);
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
		Item[] items = values.map(IngredientCompat::toItem).filter(i -> i != null).toArray(Item[]::new);
		return items.length == 0 ? EMPTY : Ingredient .of(items);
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

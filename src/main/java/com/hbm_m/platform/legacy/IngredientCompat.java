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
 * [26.x] {@code Ingredient.of(...)}/{@code Ingredient.EMPTY} with the overloads from 1.21.1.
 *
 * <p>In 26.x, there is no longer an empty Ingredient constant and no {@code of(TagKey)}/{@code of(ItemStack...)}.
 * Stonecutter rewrites all {@code Ingredient.of(}/{@code Ingredient.EMPTY} here (rules {@code mc26_ingredient_*}).
 *
 * <p>Vanilla calls appear here as {@code Ingredient .of(} (with a space) so the rule does not rewrite them.
 * The overloads mirror the old ones 1:1; component/NBT data on stacks are ignored as usual in 26.x.
 */
public final class IngredientCompat {

	/**
	 * Empty Ingredient (no items); {@code isEmpty()} returns {@code true}. {@code Ingredient.of(empty)} throws in 26.x
	 * ("Ingredients can't be empty"); the NeoForge constructor for custom ingredients does not check and sets
	 * {@code values = HolderSet.empty()} - with {@code null}, this produces a normal empty Ingredient.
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
	 * During recipe loading (26.x: registry loading), item tags are only available via the registry ops;
	 * {@code BuiltInRegistries.ITEM} has not bound them yet. If a tag is missing entirely, {@link #EMPTY}
	 * is returned - a single missing tag must not abort loading the entire world.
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
		// Not HolderSet.emptyNamed: that throws on every access to its contents
		return EMPTY;
	}

	public static Ingredient of(HolderSet<Item> items) {
		return items.isBound() && items.size() == 0 ? EMPTY : Ingredient .of(items);
	}

	/** Grid for {@code ShapedRecipePattern}: empty slots ({@link #EMPTY} or without items) become {@code Optional.empty()}. */
	public static java.util.List<java.util.Optional<Ingredient>> optionalList(java.util.List<Ingredient> grid) {
		java.util.List<java.util.Optional<Ingredient>> out = new java.util.ArrayList<>(grid.size());
		for (Ingredient ing : grid) {
			out.add(ing == null || ing == EMPTY || ing.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(ing));
		}
		return out;
	}

	/** Legacy overloads with {@code Stream<ItemStack>} or {@code Stream<ItemLike>}. */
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

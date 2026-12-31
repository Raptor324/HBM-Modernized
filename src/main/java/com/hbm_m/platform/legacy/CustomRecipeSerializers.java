package com.hbm_m.platform.legacy;

import java.util.function.Function;

import com.mojang.serialization.MapCodec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * [26.x] Replacement for {@code SimpleCraftingRecipeSerializer} (removed): a serializer that only stores the
 * category, as in 1.21.1 ({@code "category"}, default {@code misc}). Rule {@code mc26_simple_crafting_serializer}.
 */
public final class CustomRecipeSerializers {

	private CustomRecipeSerializers() {}

	public static <T extends CraftingRecipe> RecipeSerializer<T> simple(Function<CraftingBookCategory, T> factory) {
		MapCodec<T> codec = CraftingBookCategory.CODEC.fieldOf("category")
				.orElse(CraftingBookCategory.MISC)
				.xmap(factory, CraftingRecipe::category);
		StreamCodec<RegistryFriendlyByteBuf, T> streamCodec = CraftingBookCategory.STREAM_CODEC
				.<RegistryFriendlyByteBuf>cast()
				.map(factory, CraftingRecipe::category);
		return new RecipeSerializer<>(codec, streamCodec);
	}
}

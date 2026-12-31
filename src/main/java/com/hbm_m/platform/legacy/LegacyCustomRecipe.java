package com.hbm_m.platform.legacy;

import com.hbm_m.platform.recipe.PlatformRecipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * [26.x] 1.21.1-style {@code CustomRecipe} (rule {@code mc26_custom_recipe}).
 *
 * <p>In 26.x, {@code CustomRecipe} no longer has a category constructor, {@code assemble} has no registry provider,
 * and {@code getSerializer} has a narrower return type. Mod recipes keep their legacy signatures here;
 * {@code getSerializer()} is named {@code getLegacySerializer()} there per rule {@code mc26_recipe_serializer}.
 */
// Space in name: "extends CustomRecipe" would otherwise be matched by rule mc26_custom_recipe.
public abstract class LegacyCustomRecipe extends net.minecraft.world.item.crafting. CustomRecipe {

	private final CraftingBookCategory category;

	protected LegacyCustomRecipe(CraftingBookCategory category) {
		this.category = category;
	}

	@Override
	public CraftingBookCategory category() {
		return this.category;
	}

	/** Legacy signature (1.21.1). */
	public abstract ItemStack assemble(CraftingInput input, HolderLookup.Provider registries);

	@Override
	public final ItemStack assemble(CraftingInput input) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		return assemble(input, server != null ? server.registryAccess() : RegistryAccess.EMPTY);
	}

	/** Removed in 26.x; kept for existing overrides. */
	public boolean canCraftInDimensions(int width, int height) {
		return true;
	}

	/** Removed in 26.x (recipe book uses displays); kept for existing overrides. */
	public ItemStack getResultItem(HolderLookup.Provider registries) {
		return ItemStack.EMPTY;
	}

	/** Vanilla {@code RecipeSerializer} or {@code PlatformRecipeSerializer}. */
	public abstract Object getLegacySerializer();

	@SuppressWarnings({"unchecked", "rawtypes"})
	@Override
	public final RecipeSerializer<? extends CustomRecipe> getSerializer() {
		return (RecipeSerializer) PlatformRecipe.toVanillaSerializer(getLegacySerializer());
	}
}

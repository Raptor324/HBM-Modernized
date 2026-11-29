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
 * [26.x] {@code CustomRecipe} im Stil von 1.21.1 (Regel {@code mc26_custom_recipe}).
 *
 * <p>In 26.x hat {@code CustomRecipe} keinen Kategorie-Konstruktor mehr, {@code assemble} keinen Registry-Provider
 * und {@code getSerializer} einen engeren Rückgabetyp. Die Mod-Rezepte behalten hier ihre alten Signaturen;
 * {@code getSerializer()} heißt dort nach der Regel {@code mc26_recipe_serializer} {@code getLegacySerializer()}.
 */
// Leerzeichen im Namen: "extends CustomRecipe" würde sonst von der Regel mc26_custom_recipe getroffen.
public abstract class LegacyCustomRecipe extends net.minecraft.world.item.crafting. CustomRecipe {

	private final CraftingBookCategory category;

	protected LegacyCustomRecipe(CraftingBookCategory category) {
		this.category = category;
	}

	@Override
	public CraftingBookCategory category() {
		return this.category;
	}

	/** Alte Signatur (1.21.1). */
	public abstract ItemStack assemble(CraftingInput input, HolderLookup.Provider registries);

	@Override
	public final ItemStack assemble(CraftingInput input) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		return assemble(input, server != null ? server.registryAccess() : RegistryAccess.EMPTY);
	}

	/** Gibt es in 26.x nicht mehr; für bestehende Overrides. */
	public boolean canCraftInDimensions(int width, int height) {
		return true;
	}

	/** Gibt es in 26.x nicht mehr (Rezeptbuch nutzt Displays); für bestehende Overrides. */
	public ItemStack getResultItem(HolderLookup.Provider registries) {
		return ItemStack.EMPTY;
	}

	/** Vanilla-{@code RecipeSerializer} oder {@code PlatformRecipeSerializer}. */
	public abstract Object getLegacySerializer();

	@SuppressWarnings({"unchecked", "rawtypes"})
	@Override
	public final RecipeSerializer<? extends CustomRecipe> getSerializer() {
		return (RecipeSerializer) PlatformRecipe.toVanillaSerializer(getLegacySerializer());
	}
}

package com.hbm_m.platform.legacy.recipe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.hbm_m.lib.RefStrings;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/**
 * [26.x] Recipe access using the 1.21.1 API ({@code level.getRecipeManager().getAllRecipesFor(type)}, etc.).
 *
 * <p>In 26.x, {@code Level#getRecipeManager()} no longer exists, and the client receives no recipes by default.
 * Stonecutter redirects the {@code net.minecraft.world.item.crafting.RecipeManager} type to this class and
 * {@code x.getRecipeManager()} to {@link #of} (rules {@code mc26_recipe_manager*}).
 *
 * <ul>
 * <li>Server: the {@link RecipeMap} of the real {@code RecipeManager}.</li>
 * <li>Client: all {@code hbm_m} recipe types are sent during datapack sync ({@link #onDatapackSync});
 * {@link ClientRecipeCache} stores the received {@link RecipeMap}.</li>
 * </ul>
 */
@EventBusSubscriber(modid = RefStrings.MODID)
public final class RecipeManager {

	private RecipeMap recipes;
	/** Empty manager (no level/server). */
	private static final RecipeManager EMPTY = new RecipeManager(RecipeMap.EMPTY);
	/** Canonical wrappers: ModRecipeIndex caches per manager instance, so {@link #of} must return the same instance. */
	private static volatile RecipeManager lastServer;
	private static volatile RecipeManager lastClient;
	/** Vanilla manager (only known server-side), for {@link #replaceRecipes}. */
	private final net.minecraft.world.item.crafting. RecipeManager vanilla;

	private RecipeManager(RecipeMap recipes) {
		this(recipes, null);
	}

	private RecipeManager(RecipeMap recipes, net.minecraft.world.item.crafting. RecipeManager vanilla) {
		this.recipes = recipes;
		this.vanilla = vanilla;
	}

	/** Server: always the current map of the vanilla manager (after /reload or replaceRecipes). */
	private RecipeMap recipes() {
		return vanilla != null ? vanilla.recipeMap() : recipes;
	}

	/**
	 * {@code RecipeManager#replaceRecipes(list)} (NeoForge 1.21.1): replaces the server's recipe list. 26.x has
	 * no API for this; the vanilla manager's {@link RecipeMap} is swapped via reflection.
	 */
	public void replaceRecipes(List<RecipeHolder<?>> all) {
		RecipeMap map = RecipeMap.createClient(new ArrayList<>(all));
		this.recipes = map;
		if (vanilla == null) return;
		try {
			for (java.lang.reflect.Field f : net.minecraft.world.item.crafting. RecipeManager.class.getDeclaredFields()) {
				if (f.getType() == RecipeMap.class) {
					f.setAccessible(true);
					f.set(vanilla, map);
					return;
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			com.hbm_m.main.MainRegistry.LOGGER.error("[hbm_m] replaceRecipes: RecipeMap nicht ersetzbar", e);
		}
	}

	public static RecipeManager of(Level level) {
		if (level == null) {
			return EMPTY;
		}
		if (level instanceof ServerLevel serverLevel) {
			return of(serverLevel.recipeAccess());
		}
		RecipeMap map = ClientRecipeCache.recipes();
		RecipeManager client = lastClient;
		if (client == null || client.recipes != map) lastClient = client = new RecipeManager(map);
		return client;
	}

	public static RecipeManager of(MinecraftServer server) {
		// Space before the dot: otherwise the mc26_recipe_manager_of rule would rewrite this call.
		return server == null ? EMPTY : of(server .getRecipeManager());
	}

	public static RecipeManager of(net.minecraft.world.item.crafting. RecipeManager vanilla) {
		if (vanilla == null) return EMPTY;
		RecipeManager server = lastServer;
		if (server == null || server.vanilla != vanilla) lastServer = server = new RecipeManager(vanilla.recipeMap(), vanilla);
		return server;
	}

	public static RecipeManager of(RecipeManager manager) {
		return manager;
	}

	public <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> getAllRecipesFor(RecipeType<T> type) {
		return new ArrayList<>(recipes().byType(type));
	}

	public <I extends RecipeInput, T extends Recipe<I>> Optional<RecipeHolder<T>> getRecipeFor(RecipeType<T> type, I input, Level level) {
		return recipes().getRecipesFor(type, input, level).findFirst();
	}

	public Optional<RecipeHolder<?>> byKey(ResourceLocation id) {
		return Optional.ofNullable(recipes().byKey(ResourceKey.create(Registries.RECIPE, id)));
	}

	public Optional<RecipeHolder<?>> byKey(ResourceKey<Recipe<?>> key) {
		return Optional.ofNullable(recipes().byKey(key));
	}

	public Collection<RecipeHolder<?>> getRecipes() {
		return recipes().values();
	}

	/** Sends all recipe types of the mod to the client (machine GUIs, JEI, and tooltips need them there). */
	@SubscribeEvent
	public static void onDatapackSync(OnDatapackSyncEvent event) {
		List<RecipeType<?>> types = new ArrayList<>();
		for (ResourceLocation id : BuiltInRegistries.RECIPE_TYPE.keySet()) {
			if (RefStrings.MODID.equals(id.getNamespace())) {
				types.add(BuiltInRegistries.RECIPE_TYPE.getValue(id));
			}
		}
		event.sendRecipes(types);
	}
}

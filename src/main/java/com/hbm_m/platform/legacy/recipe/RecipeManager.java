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
 * [26.x] Rezeptzugriff mit der API aus 1.21.1 ({@code level.getRecipeManager().getAllRecipesFor(type)} usw.).
 *
 * <p>In 26.x gibt es {@code Level#getRecipeManager()} nicht mehr, und der Client bekommt standardmäßig keine Rezepte.
 * Stonecutter biegt den Typ {@code net.minecraft.world.item.crafting.RecipeManager} auf diese Klasse um und
 * {@code x.getRecipeManager()} auf {@link #of} (Regeln {@code mc26_recipe_manager*}).
 *
 * <ul>
 * <li>Server: die {@link RecipeMap} des echten {@code RecipeManager}.</li>
 * <li>Client: alle {@code hbm_m}-Rezepttypen werden beim Datapack-Sync mitgeschickt ({@link #onDatapackSync});
 * {@link ClientRecipeCache} merkt sich die empfangene {@link RecipeMap}.</li>
 * </ul>
 */
@EventBusSubscriber(modid = RefStrings.MODID)
public final class RecipeManager {

	private RecipeMap recipes;
	/** Leerer Manager (kein Level/Server). */
	private static final RecipeManager EMPTY = new RecipeManager(RecipeMap.EMPTY);
	/** Kanonische Wrapper: ModRecipeIndex cached pro Manager-Instanz, also muss {@link #of} dieselbe Instanz liefern. */
	private static volatile RecipeManager lastServer;
	private static volatile RecipeManager lastClient;
	/** Vanilla-Manager (nur serverseitig bekannt), für {@link #replaceRecipes}. */
	private final net.minecraft.world.item.crafting. RecipeManager vanilla;

	private RecipeManager(RecipeMap recipes) {
		this(recipes, null);
	}

	private RecipeManager(RecipeMap recipes, net.minecraft.world.item.crafting. RecipeManager vanilla) {
		this.recipes = recipes;
		this.vanilla = vanilla;
	}

	/** Server: immer die aktuelle Map des Vanilla-Managers (nach /reload oder replaceRecipes). */
	private RecipeMap recipes() {
		return vanilla != null ? vanilla.recipeMap() : recipes;
	}

	/**
	 * {@code RecipeManager#replaceRecipes(list)} (NeoForge 1.21.1): ersetzt die Rezeptliste des Servers. 26.x hat
	 * dafür keine API; die {@link RecipeMap} des Vanilla-Managers wird per Reflection getauscht.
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
		// Leerzeichen vor dem Punkt: sonst würde die Regel mc26_recipe_manager_of diesen Aufruf umschreiben.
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

	/** Schickt alle Rezepttypen des Mods an den Client (Maschinen-GUIs, JEI, Tooltips brauchen sie dort). */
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

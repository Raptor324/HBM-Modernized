package com.hbm_m.platform.legacy.recipe;

import com.hbm_m.lib.RefStrings;

import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

/** [26.x] Client-Seite von {@link RecipeManager}: die zuletzt vom Server empfangenen Rezepte. */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class ClientRecipeCache {

	private static volatile RecipeMap recipes = RecipeMap.EMPTY;

	private ClientRecipeCache() {}

	static RecipeMap recipes() {
		return recipes;
	}

	@SubscribeEvent
	public static void onRecipesReceived(RecipesReceivedEvent event) {
		recipes = event.getRecipeMap();
	}

	@SubscribeEvent
	public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
		recipes = RecipeMap.EMPTY;
	}
}

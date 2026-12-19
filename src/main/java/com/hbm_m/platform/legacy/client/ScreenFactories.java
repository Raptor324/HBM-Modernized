package com.hbm_m.platform.legacy.client;

import com.hbm_m.lib.RefStrings;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * [26.x] Ersatz für {@code MenuRegistry.registerScreenFactory} (in Architectury 22 entfernt).
 *
 * <p>Stonecutter schreibt die Aufrufe auf {@link #register} um (Regel {@code mc26_screen_factory}).
 * {@code ClientSetup#registerScreens} läuft auf NeoForge innerhalb von {@link RegisterMenuScreensEvent};
 * diese Klasse hält das Event für die Dauer der Auslieferung fest (HIGHEST setzt, LOWEST räumt ab).
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class ScreenFactories {

	private static RegisterMenuScreensEvent current;

	private ScreenFactories() {}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void begin(RegisterMenuScreensEvent event) {
		current = event;
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void end(RegisterMenuScreensEvent event) {
		current = null;
	}

	// Voll qualifiziert: "extends Screen" würde sonst von der Regel mc26_screen getroffen.
	public static <M extends AbstractContainerMenu, U extends net.minecraft.client.gui.screens.Screen & MenuAccess<M>> void register(
			MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
		if (current == null) {
			throw new IllegalStateException("Screen factories must be registered during RegisterMenuScreensEvent");
		}
		current.register(type, factory);
	}
}

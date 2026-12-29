package com.hbm_m.platform.legacy.client.item;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.LegacyItemClientHooks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * [26.x] Sammelt die Client-Extensions der Mod-Items aus den alten {@code initializeClient}-Overrides, meldet sie bei
 * {@link RegisterClientExtensionsEvent} an und registriert {@link LegacyBewlrSpecialRenderer} als {@code hbm_m:legacy_bewlr}.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyItemRenderers {

	public static final Identifier SPECIAL_TYPE = Identifier.fromNamespaceAndPath(RefStrings.MODID, "legacy_bewlr");

	private static final Map<Item, IClientItemExtensions> EXTENSIONS = new ConcurrentHashMap<>();

	private LegacyItemRenderers() {}

	public static BlockEntityWithoutLevelRenderer rendererFor(Item item) {
		IClientItemExtensions extensions = EXTENSIONS.get(item);
		// 3D-Rüstungen melden ihre Extension selbst beim Event an (ArmorClientExtensions), nicht über initializeClient.
		// Leerzeichen vor dem Namen: siehe IClientItemExtensions.
		if (extensions == null && net.neoforged.neoforge.client.extensions.common. IClientItemExtensions.of(item)
				instanceof IClientItemExtensions registered) {
			extensions = registered;
		}
		return extensions == null ? null : extensions.getCustomRenderer();
	}

	@SubscribeEvent
	public static void registerSpecialRenderers(RegisterSpecialModelRendererEvent event) {
		event.register(SPECIAL_TYPE, LegacyBewlrSpecialRenderer.Unbaked.MAP_CODEC);
	}

	@SubscribeEvent
	public static void registerItemModels(net.neoforged.neoforge.client.event.RegisterItemModelsEvent event) {
		event.register(Identifier.fromNamespaceAndPath(RefStrings.MODID, "box_duct"), BoxDuctItemModel.Unbaked.MAP_CODEC);
	}

	@SubscribeEvent
	public static void registerRangeProperties(RegisterRangeSelectItemModelPropertyEvent event) {
		event.register(Identifier.fromNamespaceAndPath(RefStrings.MODID, "legacy"), ItemProperties.LegacyProperty.MAP_CODEC);
	}

	@SubscribeEvent
	public static void registerTintSources(RegisterColorHandlersEvent.ItemTintSources event) {
		event.register(Identifier.fromNamespaceAndPath(RefStrings.MODID, "legacy_color"), ItemColors.LegacyTint.MAP_CODEC);
	}

	/**
	 * Niedrige Priorität: explizite Anmeldungen (z. B. Power-Armor in {@code ClientSetup}) gehen vor. Vorher prüfen statt
	 * die Ausnahme abzufangen: {@code registerItem} überschreibt den alten Eintrag, bevor es wegen der Dopplung wirft.
	 */
	@SubscribeEvent(priority = EventPriority.LOW)
	public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
		for (Item item : BuiltInRegistries.ITEM) {
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			if (id == null || !RefStrings.MODID.equals(id.getNamespace())) {
				continue;
			}
			if (item instanceof com.hbm_m.platform.legacy.ArchitecturySpawnEggItem egg) {
				ItemColors.registerItemColors((stack, tintIndex) -> egg.getColor(tintIndex), item);
			}
			((LegacyItemClientHooks) item).initializeClient(extensions -> {
				EXTENSIONS.put(item, extensions);
				if (!event.isItemRegistered(item)) event.registerItem(extensions, item);
			});
			if (item instanceof com.hbm_m.platform.legacy.ArmorItem && !event.isItemRegistered(item)) {
				event.registerItem(new IClientItemExtensions() {}, item);
			}
		}
		MainRegistry.LOGGER.info("[HBM-M] {} Item-Client-Extensions aus initializeClient übernommen", EXTENSIONS.size());
	}
}

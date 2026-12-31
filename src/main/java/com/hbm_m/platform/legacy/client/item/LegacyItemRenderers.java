package com.hbm_m.platform.legacy.client.item;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.LegacyItemClientHooks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * [26.x] Collects the client extensions of mod items from the legacy {@code initializeClient} overrides, registers them
 * with {@link RegisterClientExtensionsEvent}, and registers {@link LegacyBewlrSpecialRenderer} as {@code hbm_m:legacy_bewlr}.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyItemRenderers {

	public static final ResourceLocation SPECIAL_TYPE = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "legacy_bewlr");

	private static final Map<Item, IClientItemExtensions> EXTENSIONS = new ConcurrentHashMap<>();

	private LegacyItemRenderers() {}

	public static BlockEntityWithoutLevelRenderer rendererFor(Item item) {
		IClientItemExtensions extensions = EXTENSIONS.get(item);
		return extensions == null ? null : extensions.getCustomRenderer();
	}

	@SubscribeEvent
	public static void registerSpecialRenderers(RegisterSpecialModelRendererEvent event) {
		event.register(SPECIAL_TYPE, LegacyBewlrSpecialRenderer.Unbaked.MAP_CODEC);
	}

	@SubscribeEvent
	public static void registerRangeProperties(RegisterRangeSelectItemModelPropertyEvent event) {
		event.register(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "legacy"), ItemProperties.LegacyProperty.MAP_CODEC);
	}

	@SubscribeEvent
	public static void registerTintSources(RegisterColorHandlersEvent.ItemTintSources event) {
		event.register(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "legacy_color"), ItemColors.LegacyTint.MAP_CODEC);
	}

	/** Low priority: explicit registrations (e.g. power armor in {@code ClientSetup}) take precedence. */
	@SubscribeEvent(priority = EventPriority.LOW)
	public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
		for (Item item : BuiltInRegistries.ITEM) {
			ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
			if (id == null || !RefStrings.MODID.equals(id.getNamespace())) {
				continue;
			}
			if (item instanceof com.hbm_m.platform.legacy.ArchitecturySpawnEggItem egg) {
				ItemColors.registerItemColors((stack, tintIndex) -> egg.getColor(tintIndex), item);
			}
			((LegacyItemClientHooks) item).initializeClient(extensions -> {
				EXTENSIONS.put(item, extensions);
				try {
					event.registerItem(extensions, item);
				} catch (IllegalStateException alreadyRegistered) {
					// Already registered elsewhere; the renderer still remains reachable via EXTENSIONS.
				}
			});
			if (item instanceof net.minecraft.world.item.ArmorItem && !EXTENSIONS.containsKey(item)) {
				try {
					event.registerItem(new IClientItemExtensions() {}, item);
				} catch (IllegalStateException alreadyRegistered) {
					// Already registered elsewhere.
				}
			}
		}
		MainRegistry.LOGGER.info("[HBM-M] {} Item-Client-Extensions aus initializeClient übernommen", EXTENSIONS.size());
	}
}

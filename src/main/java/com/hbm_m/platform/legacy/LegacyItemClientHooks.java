package com.hbm_m.platform.legacy;

import java.util.function.Consumer;

import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * [26.x] {@code Item#initializeClient(Consumer<IClientItemExtensions>)} from NeoForge 1.21.1 (removed in 26.x;
 * extensions now only go through {@code RegisterClientExtensionsEvent}). Added via interface injection on {@code Item} so
 * existing overrides compile; {@link com.hbm_m.platform.legacy.client.item.LegacyItemRenderers} invokes them during
 * the event for all mod items.
 */
public interface LegacyItemClientHooks {

	default void initializeClient(Consumer<IClientItemExtensions> consumer) {
	}
}

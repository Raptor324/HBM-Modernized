package com.hbm_m.platform.legacy;

import java.util.function.Consumer;

import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * [26.x] {@code Item#initializeClient(Consumer<IClientItemExtensions>)} aus NeoForge 1.21.1 (in 26.x entfernt;
 * Extensions laufen nur noch über {@code RegisterClientExtensionsEvent}). Per Interface-Injection auf {@code Item}, damit
 * die bestehenden Overrides kompilieren; {@link com.hbm_m.platform.legacy.client.item.LegacyItemRenderers} ruft sie beim
 * Event für alle Mod-Items auf.
 */
public interface LegacyItemClientHooks {

	default void initializeClient(Consumer<IClientItemExtensions> consumer) {
	}
}

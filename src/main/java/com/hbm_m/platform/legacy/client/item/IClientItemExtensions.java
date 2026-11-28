package com.hbm_m.platform.legacy.client.item;

/**
 * [26.x] {@code IClientItemExtensions} mit {@link #getCustomRenderer()} aus 1.21.1. Erweitert das 26.x-Interface, damit
 * Instanzen weiter bei {@code RegisterClientExtensionsEvent} angemeldet werden können. Stonecutter biegt den Typ hierher
 * um (Regel {@code mc26_client_item_extensions}).
 */
// Leerzeichen im Namen: der voll qualifizierte NeoForge-Name würde sonst von mc26_client_item_extensions getroffen.
public interface IClientItemExtensions extends net.neoforged.neoforge.client.extensions.common. IClientItemExtensions {

	/** Eigener Item-Renderer (1.21.1); in 26.x über {@link LegacyBewlrSpecialRenderer} angebunden. */
	default BlockEntityWithoutLevelRenderer getCustomRenderer() {
		return null;
	}
}

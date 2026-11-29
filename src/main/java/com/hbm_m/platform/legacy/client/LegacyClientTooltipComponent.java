package com.hbm_m.platform.legacy.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * [26.x] {@code ClientTooltipComponent} im Stil von 1.21.1: {@code getHeight()} ohne Font und
 * {@code renderImage(font, x, y, graphics)}; 26.x fragt {@code getHeight(Font)} und {@code extractImage(…)}.
 * Regel {@code mc26_tooltip_component}.
 */
// Leerzeichen im Supertyp: sonst träfe die eigene Regel (implements ClientTooltipComponent) den Namen.
public interface LegacyClientTooltipComponent extends net.minecraft.client.gui.screens.inventory.tooltip. ClientTooltipComponent {

	int getHeight();

	@Override
	default int getHeight(Font font) {
		return getHeight();
	}

	default void renderImage(Font font, int x, int y, GuiGraphicsExtractor graphics) {
	}

	@Override
	default void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
		renderImage(font, x, y, graphics);
	}
}

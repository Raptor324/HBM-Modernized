package com.hbm_m.platform.legacy.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * [26.x] 1.21.1-style {@code ClientTooltipComponent}: {@code getHeight()} without Font and
 * {@code renderImage(font, x, y, graphics)}; 26.x calls {@code getHeight(Font)} and {@code extractImage(…)}.
 * Rule {@code mc26_tooltip_component}.
 */
// Spaces in supertype: otherwise our own rule (implements ClientTooltipComponent) would match the name.
public interface LegacyClientTooltipComponent extends net.minecraft.client.gui.screens.inventory.tooltip. ClientTooltipComponent {

	int getHeight();

	@Override
	default int getHeight(Font font) {
		return getHeight();
	}

	default void renderImage(Font font, int x, int y, GuiGraphics graphics) {
	}

	@Override
	default void extractImage(Font font, int x, int y, int width, int height, GuiGraphics graphics) {
		renderImage(font, x, y, graphics);
	}
}

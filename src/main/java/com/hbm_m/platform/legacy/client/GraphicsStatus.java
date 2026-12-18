package com.hbm_m.platform.legacy.client;

import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;

/**
 * [26.x] {@code GraphicsStatus} aus 1.21.1 ({@code options.graphicsMode().get()}). 26.x hat stattdessen
 * {@link GraphicsPreset}; {@code CUSTOM} zählt als FABULOUS, wenn „verbesserte Transparenz" an ist, sonst als FANCY.
 * Regel {@code mc26_graphics_status}.
 */
public enum GraphicsStatus {
	FAST, FANCY, FABULOUS;

	public static GraphicsStatus current(Object minecraft) {
		var options = Minecraft.getInstance().options;
		return switch (options.graphicsPreset().get()) {
			case FAST -> FAST;
			case FANCY -> FANCY;
			case FABULOUS -> FABULOUS;
			default -> options.improvedTransparency().get() ? FABULOUS : FANCY;
		};
	}
}

package com.hbm_m.platform.legacy.client;

import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;

/**
 * [26.x] {@code GraphicsStatus} from 1.21.1 ({@code options.graphicsMode().get()}). 26.x has
 * {@link GraphicsPreset} instead; {@code CUSTOM} counts as FABULOUS when "improved transparency" is on, otherwise as FANCY.
 * Rule {@code mc26_graphics_status}.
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

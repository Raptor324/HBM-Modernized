package com.hbm_m.wiaj.actor;

import net.minecraft.client.gui.Font;

/**
 * The GUI font for jar actors - or null outside the client. Scripts are also built headlessly
 * for the layout verifier (dedicated server / GameTest), where panels must construct without one.
 */
public final class WiajFonts {

	private WiajFonts() { }

	public static Font font() {
		try {
			return net.minecraft.client.Minecraft.getInstance() == null ? null : net.minecraft.client.Minecraft.getInstance().font;
		} catch (Throwable t) {
			// no client dist (dedicated server, GameTest): the class is not even loadable there
			return null;
		}
	}
}

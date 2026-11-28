package com.hbm_m.platform.legacy.client;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * [26.x] Alte Eingabe-Aufrufe auf Widgets ({@code field.keyPressed(key, scan, mods)}, {@code field.charTyped(c, mods)})
 * auf die Event-Records von 26.x. Regel {@code mc26_widget_input}; {@code super.}-Aufrufe in Screens laufen über
 * {@link LegacyScreen}/{@link LegacyContainerScreen}.
 */
public final class InputCompat {

	private InputCompat() {}

	public static boolean keyPressed(GuiEventListener listener, int keyCode, int scanCode, int modifiers) {
		return listener.keyPressed(new KeyEvent(keyCode, scanCode, modifiers));
	}

	public static boolean keyReleased(GuiEventListener listener, int keyCode, int scanCode, int modifiers) {
		return listener.keyReleased(new KeyEvent(keyCode, scanCode, modifiers));
	}

	public static boolean charTyped(GuiEventListener listener, char codePoint, int modifiers) {
		return listener.charTyped(new CharacterEvent(codePoint));
	}

	public static boolean mouseClicked(GuiEventListener listener, double x, double y, int button) {
		return listener.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y,
				new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);
	}

	public static boolean mouseReleased(GuiEventListener listener, double x, double y, int button) {
		return listener.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(x, y,
				new net.minecraft.client.input.MouseButtonInfo(button, 0)));
	}
}

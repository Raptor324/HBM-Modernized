package com.hbm_m.platform.legacy.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;

/**
 * [26.x] Ersatz für die im Mod genutzten Teile von {@code org.lwjgl.glfw.GLFW}. 26.x läuft auf SDL3; die Tastencodes
 * kommen aus {@link InputConstants}, die Abfragen über Minecraft selbst. Stonecutter biegt den Import um
 * (Regel {@code mc26_glfw}). Nur die tatsächlich benutzten Namen sind abgebildet.
 */
public final class GLFW {

	public static final int GLFW_PRESS = InputConstants.PRESS;
	public static final int GLFW_RELEASE = InputConstants.RELEASE;

	public static final int GLFW_KEY_0 = InputConstants.KEY_0;
	public static final int GLFW_KEY_1 = InputConstants.KEY_1;
	public static final int GLFW_KEY_8 = InputConstants.KEY_8;
	public static final int GLFW_KEY_C = InputConstants.KEY_C;
	public static final int GLFW_KEY_N = InputConstants.KEY_N;
	public static final int GLFW_KEY_R = InputConstants.KEY_R;
	public static final int GLFW_KEY_V = InputConstants.KEY_V;
	public static final int GLFW_KEY_X = InputConstants.KEY_X;
	public static final int GLFW_KEY_Z = InputConstants.KEY_Z;
	public static final int GLFW_KEY_F1 = InputConstants.KEY_F1;
	public static final int GLFW_KEY_F9 = InputConstants.KEY_F9;
    public static final int GLFW_KEY_F10 = InputConstants.KEY_F10;
	public static final int GLFW_KEY_UP = InputConstants.KEY_UP;
	public static final int GLFW_KEY_DOWN = InputConstants.KEY_DOWN;
	public static final int GLFW_KEY_LEFT = InputConstants.KEY_LEFT;
	public static final int GLFW_KEY_RIGHT = InputConstants.KEY_RIGHT;
	public static final int GLFW_KEY_ENTER = InputConstants.KEY_RETURN;
	public static final int GLFW_KEY_KP_ENTER = InputConstants.KEY_NUMPADENTER;
	public static final int GLFW_KEY_ESCAPE = InputConstants.KEY_ESCAPE;
	public static final int GLFW_KEY_BACKSPACE = InputConstants.KEY_BACKSPACE;
	public static final int GLFW_KEY_LEFT_SHIFT = InputConstants.KEY_LSHIFT;
	public static final int GLFW_KEY_RIGHT_SHIFT = InputConstants.KEY_RSHIFT;
	public static final int GLFW_KEY_LEFT_CONTROL = InputConstants.KEY_LCONTROL;
	public static final int GLFW_KEY_LEFT_ALT = InputConstants.KEY_LALT;

	public static final int GLFW_MOUSE_BUTTON_LEFT = InputConstants.MOUSE_BUTTON_LEFT;
	public static final int GLFW_MOUSE_BUTTON_RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
	public static final int GLFW_MOUSE_BUTTON_MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;

	private GLFW() {}

	/** Fenster-Handle wird ignoriert: es gibt nur ein Fenster. */
	public static int glfwGetKey(long window, int key) {
		return InputConstants.isKeyDown(key) ? GLFW_PRESS : GLFW_RELEASE;
	}

	public static int glfwGetMouseButton(long window, int button) {
		var mouse = Minecraft.getInstance().mouseHandler;
		boolean down = button == GLFW_MOUSE_BUTTON_LEFT ? mouse.isLeftPressed()
				: button == GLFW_MOUSE_BUTTON_RIGHT ? mouse.isRightPressed()
				: button == GLFW_MOUSE_BUTTON_MIDDLE && mouse.isMiddlePressed();
		return down ? GLFW_PRESS : GLFW_RELEASE;
	}

	/**
	 * Wurde für „gibt es einen GL-Kontext?“ genutzt. Unter 26.x: nur mit dem OpenGL-Backend von renderpearl
	 * (Vulkan → 0, Nucleus fällt dann zurück).
	 */
	public static long glfwGetCurrentContext() {
		return LegacyRenderSystem.isOpenGl() ? 1L : 0L;
	}
}

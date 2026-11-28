package com.hbm_m.platform.legacy.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;

/**
 * [26.x] {@code KeyMapping#matches(keyCode, scanCode)} aus 1.21.1 (26.x: {@code matches(KeyEvent)}).
 * Interface-Injection auf {@code KeyMapping} + {@code KeyMappingLegacyHooksMixin}.
 */
public interface LegacyKeyMappingHooks {

	default boolean matches(int keyCode, int scanCode) {
		return ((KeyMapping) (Object) this).matches(new KeyEvent(keyCode, scanCode, 0));
	}
}

package com.hbm_m.platform.legacy.client;

import java.util.function.Predicate;

/**
 * [26.x] {@code EditBox#setFilter} aus 1.21.1 (in 26.x entfernt). Per Interface-Injection auf {@code EditBox};
 * {@code mixin.client.EditBoxLegacyHooksMixin} prüft den Filter bei {@code setValue} und {@code insertText}.
 */
public interface LegacyEditBoxHooks {

	default void setFilter(Predicate<String> filter) {
		throw new IllegalStateException("EditBoxLegacyHooksMixin nicht angewendet");
	}
}

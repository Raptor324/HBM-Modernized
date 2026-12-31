package com.hbm_m.platform.legacy.client;

import java.util.function.Predicate;

/**
 * [26.x] {@code EditBox#setFilter} from 1.21.1 (removed in 26.x). Added via interface injection on {@code EditBox};
 * {@code mixin.client.EditBoxLegacyHooksMixin} checks the filter in {@code setValue} and {@code insertText}.
 */
public interface LegacyEditBoxHooks {

	default void setFilter(Predicate<String> filter) {
		throw new IllegalStateException("EditBoxLegacyHooksMixin nicht angewendet");
	}
}

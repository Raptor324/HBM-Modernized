package com.hbm_m.platform.legacy;

import java.util.Set;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;

/**
 * [26.x] Placeholder for the default components of a registry entry while they are not yet bound.
 *
 * <p>In 26.x, items only receive their components when loading data packs; however, recipes and mod setup already build
 * {@code ItemStack}s beforehand. {@code HolderReferenceLazyComponentsMixin} then returns this map. It is empty until
 * bound and forwards to the real components afterwards - so earlier stacks see the right values.
 * After first binding, it remains permanently in the holder so all stacks share the same prototype instance.
 */
public final class LazyComponentMap implements DataComponentMap {

	private volatile DataComponentMap delegate;

	public void bind(DataComponentMap map) {
		this.delegate = map instanceof LazyComponentMap lazy ? lazy.delegate : map;
	}

	public boolean isBound() {
		return delegate != null;
	}

	private DataComponentMap resolved() {
		DataComponentMap d = delegate;
		return d != null ? d : DataComponentMap.EMPTY;
	}

	@Override
	public <T> T get(DataComponentType<? extends T> type) {
		return resolved().get(type);
	}

	@Override
	public Set<DataComponentType<?>> keySet() {
		return resolved().keySet();
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o instanceof LazyComponentMap other) return resolved().equals(other.resolved());
		return resolved().equals(o);
	}

	@Override
	public int hashCode() {
		return resolved().hashCode();
	}

	@Override
	public String toString() {
		return delegate != null ? delegate.toString() : "LazyComponentMap[unbound]";
	}
}

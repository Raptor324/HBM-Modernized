package com.hbm_m.platform.legacy;

import java.util.Set;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;

/**
 * [26.x] Platzhalter fuer die Default-Komponenten eines Registry-Eintrags, solange sie noch nicht gebunden sind.
 *
 * <p>In 26.x bekommen Items ihre Komponenten erst beim Laden der Datenpakete; Rezepte und Mod-Setup bauen aber schon
 * vorher {@code ItemStack}s. {@code HolderReferenceLazyComponentsMixin} gibt dann diese Map heraus. Sie ist bis zum
 * Binden leer und leitet danach an die echten Komponenten weiter - Stacks von vorher sehen also die richtigen Werte.
 * Nach dem ersten Binden bleibt sie dauerhaft im Holder, damit alle Stacks dieselbe Prototyp-Instanz teilen.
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

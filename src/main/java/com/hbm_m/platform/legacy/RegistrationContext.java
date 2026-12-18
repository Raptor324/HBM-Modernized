package com.hbm_m.platform.legacy;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Seit 1.21.2 brauchen {@code Block.Properties} und {@code Item.Properties} ihre Registry-ID schon im
 * Konstruktor ({@code setId(...)}, sonst "Block id not set" / "Item id not set"). Statt hunderte
 * Registrierungen in ModBlocks/ModItems umzubauen, merkt sich dieser Kontext waehrend jedes
 * Architectury-{@code DeferredRegister}-Suppliers den Schluessel des Eintrags
 * ({@code mixin.DeferredRegisterEntryIdMixin}); die Properties-Mixins setzen daraus die fehlende ID
 * ({@code mixin.BlockPropertiesAutoIdMixin}, {@code mixin.ItemPropertiesAutoIdMixin}).
 *
 * <p>Geteilte Properties-Objekte (z. B. {@code ModBlocks.TABLE_PROPERTIES}) werden pro Block neu gesetzt:
 * eine automatisch vergebene ID darf ueberschrieben werden, eine explizit per {@code setId} gesetzte nie.</p>
 */
public final class RegistrationContext {

	private static final ThreadLocal<ResourceKey<?>> CURRENT = new ThreadLocal<>();
	/** Properties-Objekte, deren ID von hier stammt (Identitaet; Properties ueberschreiben equals nicht). */
	private static final Set<Object> AUTO_ASSIGNED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

	private RegistrationContext() {}

	/** Umhuellt einen Registrierungs-Supplier: waehrend {@code get()} ist {@code key} der aktuelle Eintrag. */
	public static <T> Supplier<T> wrap(Supplier<T> original, Supplier<ResourceKey<?>> key) {
		return () -> {
			ResourceKey<?> previous = CURRENT.get();
			CURRENT.set(key.get());
			try {
				return original.get();
			} finally {
				if (previous == null) CURRENT.remove();
				else CURRENT.set(previous);
			}
		};
	}

	/** Schluessel des gerade registrierten Eintrags, falls er zu {@code registry} gehoert, sonst {@code null}. */
	@SuppressWarnings("unchecked")
	public static <T> ResourceKey<T> current(ResourceKey<? extends Registry<T>> registry) {
		ResourceKey<?> key = CURRENT.get();
		return key != null && key.isFor(registry) ? (ResourceKey<T>) key : null;
	}

	/** ID setzen, wenn keine da ist oder die vorhandene automatisch fuer einen anderen Eintrag vergeben wurde. */
	public static boolean shouldAssign(Object properties, ResourceKey<?> currentId, ResourceKey<?> key) {
		return currentId == null || (!key.equals(currentId) && AUTO_ASSIGNED.contains(properties));
	}

	public static void markAutoAssigned(Object properties) {
		AUTO_ASSIGNED.add(properties);
	}
}

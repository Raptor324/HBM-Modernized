package com.hbm_m.platform.legacy;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Since 1.21.2, {@code Block.Properties} and {@code Item.Properties} require their registry ID already in the
 * constructor ({@code setId(...)}, otherwise "Block id not set" / "Item id not set"). Instead of refactoring hundreds of
 * registrations in ModBlocks/ModItems, this context tracks the entry's key during each
 * Architectury {@code DeferredRegister} supplier
 * ({@code mixin.DeferredRegisterEntryIdMixin}); the Properties mixins populate the missing ID from it
 * ({@code mixin.BlockPropertiesAutoIdMixin}, {@code mixin.ItemPropertiesAutoIdMixin}).
 *
 * <p>Shared Properties objects (e.g. {@code ModBlocks.TABLE_PROPERTIES}) are reassigned per block:
 * an automatically assigned ID may be overwritten, whereas one explicitly set via {@code setId} never is.</p>
 */
public final class RegistrationContext {

	private static final ThreadLocal<ResourceKey<?>> CURRENT = new ThreadLocal<>();
	/** Properties objects whose ID originated here (identity-based; Properties do not override equals). */
	private static final Set<Object> AUTO_ASSIGNED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

	private RegistrationContext() {}

	/** Wraps a registration supplier: during {@code get()}, {@code key} is the active entry. */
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

	/** Key of the entry currently being registered if it belongs to {@code registry}, otherwise {@code null}. */
	@SuppressWarnings("unchecked")
	public static <T> ResourceKey<T> current(ResourceKey<? extends Registry<T>> registry) {
		ResourceKey<?> key = CURRENT.get();
		return key != null && key.isFor(registry) ? (ResourceKey<T>) key : null;
	}

	/** Set ID if none is present or if the existing one was auto-assigned for another entry. */
	public static boolean shouldAssign(Object properties, ResourceKey<?> currentId, ResourceKey<?> key) {
		return currentId == null || (!key.equals(currentId) && AUTO_ASSIGNED.contains(properties));
	}

	public static void markAutoAssigned(Object properties) {
		AUTO_ASSIGNED.add(properties);
	}
}

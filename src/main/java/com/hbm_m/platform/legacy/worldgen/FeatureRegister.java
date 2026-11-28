package com.hbm_m.platform.legacy.worldgen;

import java.util.function.Supplier;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;

import dev.architectury.registry.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Ersatz für {@code DeferredRegister.create(modid, Registries.FEATURE)}: In 26.x ist {@code Registries.FEATURE}
 * ein Datenpaket-Register; registriert werden die Feature-<em>Typen</em> als {@link MapCodec} in
 * {@code Registries.FEATURE_TYPE}. {@link #register} liefert weiter die Feature-Instanz (wie früher das
 * {@code RegistrySupplier<Feature<...>>}). Regel {@code mc26_worldgen}.
 */
public final class FeatureRegister {

	private final DeferredRegister<MapCodec<? extends net.minecraft.world.level.levelgen.feature.Feature>> types;

	private FeatureRegister(String modId) {
		this.types = DeferredRegister.create(modId, Registries.FEATURE_TYPE);
	}

	/** Gleiche Signatur wie {@code DeferredRegister.create}; der Registerschlüssel wird ignoriert. */
	public static FeatureRegister create(String modId, ResourceKey<?> ignored) {
		return new FeatureRegister(modId);
	}

	public <F extends Feature<?>> Supplier<F> register(String name, Supplier<F> factory) {
		Supplier<F> instance = Suppliers.memoize(factory::get);
		types.register(name, () -> MapCodec.unit(instance));
		return instance;
	}

	public void register() {
		types.register();
	}
}

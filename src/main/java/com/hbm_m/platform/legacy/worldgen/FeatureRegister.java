package com.hbm_m.platform.legacy.worldgen;

import java.util.function.Supplier;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;

import dev.architectury.registry.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Replacement for {@code DeferredRegister.create(modid, Registries.FEATURE)}: in 26.x, {@code Registries.FEATURE}
 * is a datapack registry; the feature <em>types</em> are registered as {@link MapCodec} in
 * {@code Registries.FEATURE_TYPE}. {@link #register} still returns the feature instance (like the former
 * {@code RegistrySupplier<Feature<...>>}). Rule {@code mc26_worldgen}.
 */
public final class FeatureRegister {

	private final DeferredRegister<MapCodec<? extends net.minecraft.world.level.levelgen.feature.Feature>> types;

	private FeatureRegister(String modId) {
		this.types = DeferredRegister.create(modId, Registries.FEATURE_TYPE);
	}

	/** Same signature as {@code DeferredRegister.create}; the registry key is ignored. */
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

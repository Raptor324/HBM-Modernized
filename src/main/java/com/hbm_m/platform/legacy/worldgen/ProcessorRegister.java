package com.hbm_m.platform.legacy.worldgen;

import java.util.function.Supplier;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;

import dev.architectury.registry.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Replacement for {@code DeferredRegister.create(modid, Registries.STRUCTURE_PROCESSOR)}: in 26.x, the registry
 * holds the {@link MapCodec}s directly. {@link #register} still returns the old {@link StructureProcessorType}.
 * Rule {@code mc26_processor}.
 */
public final class ProcessorRegister {

	private final DeferredRegister<MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor>> codecs;

	private ProcessorRegister(String modId) {
		this.codecs = DeferredRegister.create(modId, Registries.STRUCTURE_PROCESSOR);
	}

	/** Same signature as {@code DeferredRegister.create}; the registry key is ignored. */
	public static ProcessorRegister create(String modId, ResourceKey<?> ignored) {
		return new ProcessorRegister(modId);
	}

	public <P extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor> Supplier<StructureProcessorType<P>> register(
			String name, Supplier<StructureProcessorType<P>> factory) {
		Supplier<StructureProcessorType<P>> type = Suppliers.memoize(factory::get);
		codecs.register(name, () -> type.get().codec());
		return type;
	}

	public void register() {
		codecs.register();
	}
}

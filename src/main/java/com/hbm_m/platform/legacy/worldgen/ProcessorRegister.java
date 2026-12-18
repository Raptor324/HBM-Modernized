package com.hbm_m.platform.legacy.worldgen;

import java.util.function.Supplier;

import com.google.common.base.Suppliers;
import com.mojang.serialization.MapCodec;

import dev.architectury.registry.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

/**
 * [26.x] Ersatz für {@code DeferredRegister.create(modid, Registries.STRUCTURE_PROCESSOR)}: In 26.x enthält das Register
 * die {@link MapCodec}s selbst. {@link #register} liefert weiter den alten {@link StructureProcessorType}.
 * Regel {@code mc26_processor}.
 */
public final class ProcessorRegister {

	private final DeferredRegister<MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor>> codecs;

	private ProcessorRegister(String modId) {
		this.codecs = DeferredRegister.create(modId, Registries.STRUCTURE_PROCESSOR);
	}

	/** Gleiche Signatur wie {@code DeferredRegister.create}; der Registerschlüssel wird ignoriert. */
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

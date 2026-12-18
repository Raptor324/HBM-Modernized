package com.hbm_m.platform.legacy.worldgen;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.levelgen.structure.templatesystem.NopProcessor;

/**
 * [26.x] {@code StructureProcessorType<P>} aus 1.21.1. In 26.x registriert {@code STRUCTURE_PROCESSOR} direkt den
 * {@link MapCodec}; {@link ProcessorRegister} trägt {@link #codec()} ein. Regel {@code mc26_processor}.
 */
@FunctionalInterface
public interface StructureProcessorType<P extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor> {

	StructureProcessorType<NopProcessor> NOP = () -> NopProcessor.MAP_CODEC;

	MapCodec<P> codec();
}

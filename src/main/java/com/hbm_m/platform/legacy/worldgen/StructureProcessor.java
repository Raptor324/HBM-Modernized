package com.hbm_m.platform.legacy.worldgen;

import com.mojang.serialization.MapCodec;

/**
 * [26.x] {@code StructureProcessor} in the style of 1.21.1: in 26.x, the processor is an interface with {@code codec()}
 * instead of {@code getType()}. The mod processors keep {@code getType()}; {@link #codec()} queries the type.
 * Rule {@code mc26_processor}.
 */
public abstract class StructureProcessor implements net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor {

	protected abstract StructureProcessorType<?> getType();

	@Override
	public final MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor> codec() {
		return getType().codec();
	}
}

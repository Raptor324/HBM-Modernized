package com.hbm_m.platform.legacy.worldgen;

import com.mojang.serialization.MapCodec;

/**
 * [26.x] {@code StructureProcessor} im Stil von 1.21.1: In 26.x ist der Prozessor ein Interface mit {@code codec()}
 * statt {@code getType()}. Die Mod-Prozessoren behalten {@code getType()}; {@link #codec()} fragt den Typ.
 * Regel {@code mc26_processor}.
 */
public abstract class StructureProcessor implements net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor {

	protected abstract StructureProcessorType<?> getType();

	@Override
	public final MapCodec<? extends net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor> codec() {
		return getType().codec();
	}
}

package com.hbm_m.platform.legacy.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** [26.x] Context like {@code FeaturePlaceContext} in 1.21.1 (without {@code topFeature}). */
public record FeaturePlaceContext<FC>(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random,
		BlockPos origin, FC config) {
}

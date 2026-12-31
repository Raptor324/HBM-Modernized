package com.hbm_m.platform.legacy.worldgen;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * [26.x] {@code Feature<FC>} in the style of 1.21.1. In 26.x, {@code Feature} is an interface whose instances
 * are datapack entries (formerly {@code ConfiguredFeature}); the types are registered as {@link MapCodec} in
 * {@code FEATURE_TYPE} ({@link FeatureRegister}).
 *
 * <p>The mod features require no configuration ({@link NoneFeatureConfiguration}); the configuration is decoded
 * from an empty JSON object, and the codec is a unit codec (every file with the type yields this feature).
 * Stonecutter redirects the imports (rule {@code mc26_worldgen}).
 */
public abstract class Feature<FC> implements net.minecraft.world.level.levelgen.feature.Feature {

	private final Codec<FC> configCodec;
	private FC config;

	protected Feature(Codec<FC> configCodec) {
		this.configCodec = configCodec;
	}

	/** Legacy entry point. */
	public abstract boolean place(FeaturePlaceContext<FC> context);

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		return place(new FeaturePlaceContext<>(level, generator, random, origin, config()));
	}

	@Override
	public MapCodec<? extends net.minecraft.world.level.levelgen.feature.Feature> codec() {
		return MapCodec.unit(this);
	}

	private FC config() {
		if (config == null) {
			config = configCodec.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();
		}
		return config;
	}
}

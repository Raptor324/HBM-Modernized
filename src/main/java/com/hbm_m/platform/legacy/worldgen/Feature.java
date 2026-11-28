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
 * [26.x] {@code Feature<FC>} im Stil von 1.21.1. In 26.x ist {@code Feature} ein Interface, dessen Instanzen
 * Datenpaket-Einträge sind (früher {@code ConfiguredFeature}); die Typen werden als {@link MapCodec} in
 * {@code FEATURE_TYPE} registriert ({@link FeatureRegister}).
 *
 * <p>Die Mod-Features brauchen keine Konfiguration ({@link NoneFeatureConfiguration}); die Konfiguration wird aus
 * einem leeren JSON-Objekt dekodiert, der Codec ist eine Einheit (jede Datei mit dem Typ ergibt dieses Feature).
 * Stonecutter biegt die Imports um (Regel {@code mc26_worldgen}).
 */
public abstract class Feature<FC> implements net.minecraft.world.level.levelgen.feature.Feature {

	private final Codec<FC> configCodec;
	private FC config;

	protected Feature(Codec<FC> configCodec) {
		this.configCodec = configCodec;
	}

	/** Alter Einstiegspunkt. */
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

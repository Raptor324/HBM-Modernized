package com.hbm_m.platform.legacy.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

/**
 * [26.x] Ersatz für {@code CarverConfiguration}: In 26.x gibt es nur noch Luft-Carver ({@code CarverOutput#carve}).
 * Die 1.7.10-MapGen-Generatoren ({@code LegacyMapGenCarver}) laufen deshalb als {@link Feature}; von der Konfiguration
 * bleibt nur {@link #probability} (Standard 1.0). Regel {@code mc26_carver}.
 */
public final class CarverConfiguration {

	public static final MapCodec<CarverConfiguration> CODEC = Codec.FLOAT.optionalFieldOf("probability", 1.0F)
			.xmap(CarverConfiguration::new, c -> c.probability);

	public final float probability;

	public CarverConfiguration(float probability) {
		this.probability = probability;
	}
}

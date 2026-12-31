package com.hbm_m.platform.legacy.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

/**
 * [26.x] Replacement for {@code CarverConfiguration}: in 26.x only air carvers exist ({@code CarverOutput#carve}).
 * The 1.7.10 MapGen generators ({@code LegacyMapGenCarver}) therefore run as {@link Feature}; only {@link #probability}
 * remains of the configuration (default 1.0). Rule {@code mc26_carver}.
 */
public final class CarverConfiguration {

	public static final MapCodec<CarverConfiguration> CODEC = Codec.FLOAT.optionalFieldOf("probability", 1.0F)
			.xmap(CarverConfiguration::new, c -> c.probability);

	public final float probability;

	public CarverConfiguration(float probability) {
		this.probability = probability;
	}
}

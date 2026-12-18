package com.hbm_m.platform.legacy.worldgen;

import com.mojang.serialization.Codec;

/** [26.x] {@code NoneFeatureConfiguration} aus 1.21.1 (keine Konfiguration). */
public final class NoneFeatureConfiguration {

	public static final NoneFeatureConfiguration INSTANCE = new NoneFeatureConfiguration();
	public static final Codec<NoneFeatureConfiguration> CODEC = com.mojang.serialization.MapCodec.unitCodec(INSTANCE);

	public NoneFeatureConfiguration() {
	}
}

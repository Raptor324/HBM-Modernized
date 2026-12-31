package com.hbm_m.world.gen.nbt.selector;

import com.hbm_m.world.gen.LegacyBiome;
import com.hbm_m.world.gen.nbt.BlockSelector;

/** 1:1 {@code BiomeBlockSelector}: selector that knows the biome of the current build section. */
public abstract class BiomeBlockSelector extends BlockSelector {

    public LegacyBiome nextBiome;
}

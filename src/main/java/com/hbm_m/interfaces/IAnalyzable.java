package com.hbm_m.interfaces;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** 1:1 {@code com.hbm.blocks.IAnalyzable}: debug lines for the analyzer tool. */
public interface IAnalyzable {

    List<String> getDebugInfo(Level world, BlockPos pos);
}

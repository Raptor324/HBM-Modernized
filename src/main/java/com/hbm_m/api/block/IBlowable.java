package com.hbm_m.api.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** 1:1 {@code api.hbm.block.IBlowable}: blocks that a fan ({@code MachineFan}) blows onto. */
public interface IBlowable {

    void applyFan(Level world, BlockPos pos, Direction dir, int dist);
}

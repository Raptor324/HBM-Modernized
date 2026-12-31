package com.hbm_m.api.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 1:1 {@code api.hbm.block.IInsertable}: blocks into which the piston inserter can push items. */
public interface IInsertable {

    /** @param dir direction in which items are pushed (away from the inserter). */
    boolean insertItem(Level world, BlockPos pos, Direction dir, ItemStack stack);
}

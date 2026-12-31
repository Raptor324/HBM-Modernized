package com.hbm_m.api.block;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.material.Mats.MaterialStack;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code api.hbm.block.ICrucibleAcceptor}: accepts molten material - via pouring from above (with exact
 * impact point) or lateral flowing. Implemented by the block in the original, by the block entity in the port
 * (the core for multiblocks). Returns the remainder, or {@code null} if everything was accepted.
 */
public interface ICrucibleAcceptor {

    /*
     * Pouring: The metal leaves the channel/crucible and usually (but not always) falls down. The additional double coords give a more precise impact location.
     * Also useful for entities like large crucibles since they are filled from the top.
     */
    boolean canAcceptPartialPour(Level world, BlockPos pos, double dX, double dY, double dZ, Direction side, MaterialStack stack);
    @Nullable MaterialStack pour(Level world, BlockPos pos, double dX, double dY, double dZ, Direction side, MaterialStack stack);

    /*
     * Flowing: The "safe" transfer of metal using a channel or other means, usually from block to block and usually horizontally (but not necessarily).
     */
    boolean canAcceptPartialFlow(Level world, BlockPos pos, Direction side, MaterialStack stack);
    @Nullable MaterialStack flow(Level world, BlockPos pos, Direction side, MaterialStack stack);
}

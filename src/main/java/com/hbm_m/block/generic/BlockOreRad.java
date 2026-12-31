package com.hbm_m.block.generic;

import com.hbm_m.radiation.ChunkRadiationManager;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 {@code BlockOre(Material, rad, max)} ({@code ore_schrabidium} only): setTickRandomly(true), every
 * {@code tickRate} = 20 ticks the block increases chunk radiation by {@code rad} and reschedules itself.
 * Random ticks run through the same tick method as in the original. Inherits BlockOre behavior (oil ore shifting).
 */
public class BlockOreRad extends BlockOre {

    private final float rad;

    public BlockOreRad(Properties properties, float rad, float max) {
        super(properties.randomTicks());
        this.rad = rad;
    }

    /** Original {@code tickRate}: 20 with radiation, otherwise 100. */
    public int tickRate() {
        return this.rad > 0 ? 20 : 100;
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);

        if (this.rad > 0 && !world.isClientSide)
            world.scheduleTick(pos, this, this.tickRate());
    }

    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource rand) {
        if (this.rad > 0) {
            ChunkRadiationManager.incrementRad(world, pos.getX(), pos.getY(), pos.getZ(), rad);
            world.scheduleTick(pos, this, this.tickRate());
        }
    }
}

package com.hbm_m.block.generic;

import com.hbm_m.block.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 {@link com.hbm.blocks.generic.BlockDeadPlant} ({@code plant_dead}, metadata GENERIC/GRASS/FLOWER/BIGFLOWER/FERN
 * as separate blocks {@code plant_dead} = GENERIC and {@code plant_dead_<type>}): cross-shaped dead plant without
 * collision, valid only on grass, dirt, wasteland dirt, oily dirt, and dead dirt, breaks with no drop.
 */
public class BlockDeadPlant extends BushBlock {

    public BlockDeadPlant(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter world, BlockPos pos) {
        Block block = state.getBlock();
        return block == Blocks.GRASS_BLOCK || block == Blocks.DIRT || block == ModBlocks.WASTE_EARTH.get()
                || block == ModBlocks.DIRT_OILY.get() || block == ModBlocks.DIRT_DEAD.get();
    }
    //? if >= 1.21.1 {
    /*public static final com.mojang.serialization.MapCodec<BlockDeadPlant> CODEC = simpleCodec(BlockDeadPlant::new);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BushBlock> codec() { return CODEC; }
    *///?}
}

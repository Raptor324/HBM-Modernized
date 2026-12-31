package com.hbm_m.block.fluid;

import java.util.function.Supplier;

import com.hbm_m.damagesource.ModDamageSources;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

/**
 * 1:1 port of {@code AcidBlock}: kills anything that enters it (10000 damage) and dissolves every
 * adjacent block that is not acid itself - on every flow tick and every neighbor update.
 */
public class AcidBlock extends HbmFluidBlock {

    public AcidBlock(Supplier<? extends FlowingFluid> fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    public Boolean canDisplace(BlockGetter level, BlockPos pos, BlockState target) {
        if (!target.getFluidState().isEmpty()) return false;
        return null;
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        setInWeb(entity, state);
        entity.hurt(ModDamageSources.acid(level), 10000F);
    }

    @Override
    public void onFluidTick(Level level, BlockPos pos, BlockState state) {
        for (Direction d : Direction.values()) reactToBlocks(level, pos.relative(d));
    }

    @Override
    protected void onNeighborChange(Level level, BlockPos pos, BlockState state) {
        for (Direction d : Direction.values()) reactToBlocks(level, pos.relative(d));
    }

    public void reactToBlocks(Level level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return;
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() != this && !s.isAir()) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }
}

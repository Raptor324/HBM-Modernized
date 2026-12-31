package com.hbm_m.inventory.fluid;

import com.hbm_m.block.fluid.HbmFluidBlock;

import dev.architectury.core.fluid.ArchitecturyFlowingFluid;
import dev.architectury.core.fluid.ArchitecturyFluidAttributes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * World fluid with the hooks needed by HBM's {@code BlockFluidClassic} subclasses: the
 * block receives every flow tick ({@code updateTick}), gets random ticks on request, and
 * decides via {@code canDisplace} where the fluid flows.
 */
public final class HbmFlowingFluid {

    private HbmFlowingFluid() {}

    private static HbmFluidBlock block(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof HbmFluidBlock b ? b : null;
    }

    private static Boolean displace(BlockGetter level, BlockState from, BlockPos to, BlockState toState) {
        return from.getBlock() instanceof HbmFluidBlock b ? b.canDisplace(level, to, toState) : null;
    }

    /** E14 (Fork, only with Space addon): schrabidic acid with default quantaPerBlock (8) = dropOff 1 instead of 2. */
    static int forkDropOff(Fluid self, int dropOff) {
        if (com.hbm_m.api.space.SpaceApi.forkActive() && self.isSame(WorldFluids.SCHRABIDIC.getSource())) return 1;
        return dropOff;
    }

    public static class Source extends ArchitecturyFlowingFluid.Source {
        private final ArchitecturyFluidAttributes visuals;

        public Source(ArchitecturyFluidAttributes attributes) {
            super(attributes);
            this.visuals = attributes;
        }

        public ArchitecturyFluidAttributes visuals() { return visuals; }

        @Override
        protected int getDropOff(net.minecraft.world.level.LevelReader level) {
            return forkDropOff(this, super.getDropOff(level));
        }

        //? if <26.1 {
        @Override
        public void tick(Level level, BlockPos pos, FluidState state) {
            super.tick(level, pos, state);
            HbmFluidBlock b = block(level, pos);
            if (b != null) b.onFluidTick(level, pos, level.getBlockState(pos));
        }
        //?} else {
        /*@Override
        public void tick(ServerLevel level, BlockPos pos, BlockState blockState, FluidState state) {
            super.tick(level, pos, blockState, state);
            HbmFluidBlock b = block(level, pos);
            if (b != null) b.onFluidTick(level, pos, level.getBlockState(pos));
        }
        *///?}

        @Override
        protected boolean isRandomlyTicking() {
            return true;
        }

        //? if <26.1 {
        @Override
        protected void randomTick(Level level, BlockPos pos, FluidState state, RandomSource random) {
            HbmFluidBlock b = block(level, pos);
            if (b != null && b.ticksRandomly() && level instanceof ServerLevel sl) b.onRandomFluidTick(sl, pos, level.getBlockState(pos), random);
        }

        @Override
        protected boolean canSpreadTo(BlockGetter level, BlockPos fromPos, BlockState fromState, Direction dir, BlockPos toPos,
                                      BlockState toState, FluidState toFluid, Fluid fluid) {
            Boolean r = displace(level, fromState, toPos, toState);
            if (r != null && !r) return false;
            if (r != null && toFluid.isEmpty()) return true;
            return super.canSpreadTo(level, fromPos, fromState, dir, toPos, toState, toFluid, fluid);
        }
        //?} else {
        /*@Override
        protected void randomTick(ServerLevel level, BlockPos pos, FluidState state, RandomSource random) {
            HbmFluidBlock b = block(level, pos);
            if (b != null && b.ticksRandomly()) b.onRandomFluidTick(level, pos, level.getBlockState(pos), random);
        }

        // 26.x: canSpreadTo ist privat; das Verbot, andere Blöcke zu verdrängen, greift hier beim Ausbreiten.
        @Override
        protected void spreadTo(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target) {
            if (Boolean.FALSE.equals(displace(level, target.createLegacyBlock(), pos, state))) return;
            super.spreadTo(level, pos, state, direction, target);
        }
        *///?}
    }

    public static class Flowing extends ArchitecturyFlowingFluid.Flowing {
        private final ArchitecturyFluidAttributes visuals;

        public Flowing(ArchitecturyFluidAttributes attributes) {
            super(attributes);
            this.visuals = attributes;
        }

        public ArchitecturyFluidAttributes visuals() { return visuals; }

        @Override
        protected int getDropOff(net.minecraft.world.level.LevelReader level) {
            return forkDropOff(this, super.getDropOff(level));
        }

        //? if <26.1 {
        @Override
        public void tick(Level level, BlockPos pos, FluidState state) {
            super.tick(level, pos, state);
            HbmFluidBlock b = block(level, pos);
            if (b != null) b.onFluidTick(level, pos, level.getBlockState(pos));
        }
        //?} else {
        /*@Override
        public void tick(ServerLevel level, BlockPos pos, BlockState blockState, FluidState state) {
            super.tick(level, pos, blockState, state);
            HbmFluidBlock b = block(level, pos);
            if (b != null) b.onFluidTick(level, pos, level.getBlockState(pos));
        }
        *///?}

        @Override
        protected boolean isRandomlyTicking() {
            return true;
        }

        //? if <26.1 {
        @Override
        protected void randomTick(Level level, BlockPos pos, FluidState state, RandomSource random) {
            HbmFluidBlock b = block(level, pos);
            if (b != null && b.ticksRandomly() && level instanceof ServerLevel sl) b.onRandomFluidTick(sl, pos, level.getBlockState(pos), random);
        }

        @Override
        protected boolean canSpreadTo(BlockGetter level, BlockPos fromPos, BlockState fromState, Direction dir, BlockPos toPos,
                                      BlockState toState, FluidState toFluid, Fluid fluid) {
            Boolean r = displace(level, fromState, toPos, toState);
            if (r != null && !r) return false;
            if (r != null && toFluid.isEmpty()) return true;
            return super.canSpreadTo(level, fromPos, fromState, dir, toPos, toState, toFluid, fluid);
        }
        //?} else {
        /*@Override
        protected void randomTick(ServerLevel level, BlockPos pos, FluidState state, RandomSource random) {
            HbmFluidBlock b = block(level, pos);
            if (b != null && b.ticksRandomly()) b.onRandomFluidTick(level, pos, level.getBlockState(pos), random);
        }

        // 26.x: canSpreadTo ist privat; das Verbot, andere Blöcke zu verdrängen, greift hier beim Ausbreiten.
        @Override
        protected void spreadTo(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target) {
            if (Boolean.FALSE.equals(displace(level, target.createLegacyBlock(), pos, state))) return;
            super.spreadTo(level, pos, state, direction, target);
        }
        *///?}
    }
}

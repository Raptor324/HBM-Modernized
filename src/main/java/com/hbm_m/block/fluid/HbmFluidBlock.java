package com.hbm_m.block.fluid;

import java.util.function.Supplier;

import dev.architectury.core.block.ArchitecturyLiquidBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.phys.Vec3;

/**
 * Base for world fluids (port of Forge's {@code BlockFluidClassic} as used by HBM).
 * The fluid itself ({@link com.hbm_m.inventory.fluid.HbmFlowingFluid}) calls {@link #onFluidTick}
 * on each flow tick - matching the original {@code updateTick}, where blocks corrode their surroundings.
 * {@link #canDisplace} mirrors the original {@code canDisplace} and decides where the fluid may flow.
 */
public class HbmFluidBlock extends ArchitecturyLiquidBlock {

    public HbmFluidBlock(Supplier<? extends FlowingFluid> fluid, Properties properties) {
        super(fluid, properties);
    }

    /** Original {@code updateTick} after {@code super.updateTick} - per flow tick. */
    public void onFluidTick(Level level, BlockPos pos, BlockState state) { }

    /** Original {@code updateTick} via {@code setTickRandomly(true)} - random tick. */
    public void onRandomFluidTick(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) { }

    public boolean ticksRandomly() {
        return false;
    }

    /**
     * Original {@code canDisplace}: {@code null} = let Vanilla decide, otherwise forced.
     * In the original, {@code BlockFluidClassic} does not displace other fluids if the block
     * explicitly forbids it, like mud/acid.
     */
    public Boolean canDisplace(BlockGetter level, BlockPos pos, BlockState target) {
        return null;
    }

    /** Original {@code entity.setInWeb()} - Spinnennetz-Bremse. */
    protected static void setInWeb(Entity entity, BlockState state) {
        entity.makeStuckInBlock(state, new Vec3(0.25D, 0.05D, 0.25D));
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, level, pos, block, fromPos, moving);
        if (!level.isClientSide) onNeighborChange(level, pos, state);
    }

    /** Original {@code onNeighborBlockChange} after {@code super}. */
    protected void onNeighborChange(Level level, BlockPos pos, BlockState state) { }
}

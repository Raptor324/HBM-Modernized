package com.hbm_m.blockentity.machines.albion;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shared derivation of the beam axis from a component's facing direction.
 *
 * <p>The original computes {@code ForgeDirection.getOrientation(meta - 10).getRotation(DOWN)} - so the
 * axis is perpendicular to the facing direction ({@code getCounterClockWise()}, since {@code UP} maps
 * to {@code getClockWise()} in {@code MultiblockStructureHelper.rotatePorts}).</p>
 */
public final class PAOrientation {

    private PAOrientation() {}

    public static Direction facingOf(BlockState state) {
        return state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING)
                : Direction.NORTH;
    }

    /** The axis along which the beam travels through this component. */
    public static Direction beamAxis(BlockState state) {
        return facingOf(state).getCounterClockWise();
    }
}

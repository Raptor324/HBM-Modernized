package com.hbm_m.blockentity.machines.pile;

import net.minecraft.core.Direction;

/**
 * 1:1 port of {@code TileEntityPileCore.PileOrientation}: the axis the pile stands along.
 *
 * <p>It is determined by the side from which it was assembled. A channel lying along this axis
 * is a fuel channel; a channel perpendicular to it is a vent channel.</p>
 */
public enum PileOrientation {
    NORTH_SOUTH,
    EAST_WEST,
    NEITHER;

    public static PileOrientation of(Direction dir) {
        if (dir == Direction.NORTH || dir == Direction.SOUTH) return NORTH_SOUTH;
        if (dir == Direction.EAST || dir == Direction.WEST) return EAST_WEST;
        return NEITHER;
    }
}

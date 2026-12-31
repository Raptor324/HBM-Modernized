package com.hbm_m.api.pneumatic;

import net.minecraft.core.Direction;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code IPneumaticConnector} (1.7.10): which sides of a block can connect to the
 * pneumatic tube network.
 *
 * @implNote {@code dir} is the side of <b>this</b> block, not that of the neighbor trying
 *           to connect.
 */
public interface IPneumaticConnector {

    default boolean canConnectPneumatic(@Nullable Direction dir) {
        return dir != null;
    }
}

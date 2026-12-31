package com.hbm_m.blockentity.machines.pile;

import net.minecraft.core.Direction;

/**
 * 1:1 port of {@code TileEntityPileCore.PileChannelType}.
 *
 * <p>Vertical channels are always control rod channels. Horizontal ones depend on whether they
 * lie along the pile's axis (fuel) or perpendicular to it (ventilation).</p>
 */
public enum PileChannelType {
    FUEL,
    VENTILATION,
    CONTROL;

    public static PileChannelType of(Direction channelDir, PileOrientation pileOrientation) {
        if (channelDir == Direction.UP || channelDir == Direction.DOWN) return CONTROL;
        if (PileOrientation.of(channelDir) == pileOrientation) return FUEL;
        return VENTILATION;
    }
}

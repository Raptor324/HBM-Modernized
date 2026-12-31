package com.hbm_m.interfaces;

/**
 * Port of {@code api.hbm.tile.IHeatSource} (1.7.10 Original) - minimal heat-network contract.
 * A block below a heat CONSUMER (e.g. Stirling Engine) implementing this interface can be drained
 * for heat each tick. Currently produced by the Basic Boiler; consumed by the Stirling Engine
 * family.
 */
public interface IHeatSource {

    int getHeatStored();

    int getMaxHeatStored();

    void useUpHeat(int amount);

    /**
     * Original {@code TileEntityProxyCombo.heatSource()}: may the phantom part at {@code localOffset} (grid offset to the
     * core, before rotation, see {@code UniversalMachinePartBlockEntity.getLocalOffsetFromController}) expose this heat source
     * externally? Default {@code false} = HBM behavior (parts are not a heat source).
     * Space addon: Dyson heat converter (cells above the core).
     */
    default boolean providesHeatThroughPart(@org.jetbrains.annotations.Nullable net.minecraft.core.BlockPos localOffset) {
        return false;
    }
}

package com.hbm_m.blockentity.network;

import net.minecraft.core.BlockPos;

/**
 * Port of {@code com.hbm.tileentity.network.IDroneLinkable} (1.7.10 Original). Implemented by
 * {@link MachineDroneCrateBlockEntity} and {@link MachineDroneWaypointBlockEntity} - the two
 * Pipeline-A blocks ("manual linking" via {@link com.hbm_m.item.tools_and_armor.ItemDroneLinker}).
 */
public interface IDroneLinkable {
    /** The point where an {@link com.hbm_m.entity.drone.EntityDeliveryDrone} docks (typically 1 block above the block). */
    BlockPos getDronePoint();

    void setNextTarget(BlockPos target);
}

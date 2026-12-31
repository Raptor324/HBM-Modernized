package com.hbm_m.api.space;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Space API (W-R6C-2/3): satellite hooks for NTM Space. All {@code default} methods = HBM behavior (Earth); the addon
 * sets an implementation via {@link SpaceApi#setSatelliteHooks}.
 */
public interface SatelliteHooks {

    /** Default without addon. */
    SatelliteHooks DEFAULT = new SatelliteHooks() { };

    /**
     * Level whose satellite data applies at position x/z. Original NTM Space {@code SatelliteSavedData.getData(world, x, z)}:
     * in the orbit dimension, the level of the body orbited by the station at x/z. Default: {@code level}.
     */
    default ServerLevel satelliteLevel(ServerLevel level, int x, int z) {
        return level;
    }

    /**
     * Original {@code XSatelliteRegistry.orbit} (Space: orbital data from the item, target body per type). {@code true} =
     * handled by addon; {@code false} = HBM default {@code SatelliteManager.orbit} in {@link #satelliteLevel}.
     */
    default boolean orbit(ServerLevel level, ItemStack stack, int freq, double x, double y, double z) {
        return false;
    }

    /**
     * Satellite linker copied frequency from {@code source} to {@code target} (Original Space
     * {@code TileEntityMachineSatLinker}: followed by {@code SatelliteBase.copyItemData}, only for satellite items).
     */
    default void onLinkerCopy(ItemStack source, ItemStack target) { }

    /**
     * W-R6C-4: {@code false} hides HBM's own {@code satchip.*} description on a satellite item (Original
     * Space: {@code ItemSatellite} with its own tooltip). Default: always show.
     */
    default boolean showHbmChipDescription(ItemStack stack) {
        return true;
    }
}

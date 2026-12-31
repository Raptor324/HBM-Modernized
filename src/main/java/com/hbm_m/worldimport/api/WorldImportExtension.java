package com.hbm_m.worldimport.api;

import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.nio.file.Path;

/**
 * Extension point allowing addons (for example space or orbital addons) to participate
 * in external {@code hbm:*} world conversion without coupling the core importer to addon classes.
 */
public interface WorldImportExtension {

    String id();

    /** Register extra block, item, block-entity, fluid, or entity mappings. */
    default void registerTables(ImportTables tables) {}

    /** Hook invoked after a terrain chunk has been converted during the pure NBT FILES phase. */
    default void onChunkConverted(String dimensionId, CompoundTag chunk) {}

    /** Hook invoked for addon-owned saved data files in a dimension folder. */
    default void onSavedData(String dimensionId, Path dimFolder, String fileName, CompoundTag content) {}

    /** Hook invoked during the LIVE phase for custom records queued by this extension. */
    default boolean onLiveRecord(ServerLevel level, String kind, CompoundTag record) {
        return false;
    }
}

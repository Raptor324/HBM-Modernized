package com.hbm_m.api.block;

import net.minecraft.nbt.CompoundTag;

/**
 * Port of {@code com.hbm.tileentity.IPersistentNBT}: machines that preserve their contents (tanks, charge) in
 * the item when broken. {@link #writeNBT} writes the values to preserve in the block entity's own storage
 * format (leave empty = preserve nothing). The loot function {@code hbm_m:persistent_nbt} stores them as
 * {@code BlockEntityTag}; on placement, Vanilla loads them back via {@code load} (original {@code restoreData}).
 */
public interface IPersistentNBT {

    String NBT_PERSISTENT_KEY = "persistent";

    void writeNBT(CompoundTag nbt);
}

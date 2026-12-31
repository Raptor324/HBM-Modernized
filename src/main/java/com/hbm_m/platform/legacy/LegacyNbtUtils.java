package com.hbm_m.platform.legacy;

import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] Since DataVersion 5006, {@link NbtUtils#readBlockState} only reads {@code id}/{@code properties}. Structure files
 * (NBTStructure, DataVersion 1.20.1) and old block entity data write {@code Name}/{@code Properties}; without
 * renaming, these turned into air. Reads both formats (rule {@code mc26_legacy_block_state}).
 */
public final class LegacyNbtUtils {

	private LegacyNbtUtils() {}

	public static BlockState readBlockState(HolderGetter<Block> blocks, CompoundTag tag) {
		if (tag != null && !tag.contains("id") && tag.contains(NbtUtils.LEGACY_BLOCK_STATE_ID_TAG)) {
			CompoundTag modern = tag.copy();
			modern.put("id", modern.get(NbtUtils.LEGACY_BLOCK_STATE_ID_TAG));
			modern.remove(NbtUtils.LEGACY_BLOCK_STATE_ID_TAG);
			if (modern.contains(NbtUtils.LEGACY_BLOCKSTATE_PROPERTY_TAG)) {
				modern.put("properties", modern.get(NbtUtils.LEGACY_BLOCKSTATE_PROPERTY_TAG));
				modern.remove(NbtUtils.LEGACY_BLOCKSTATE_PROPERTY_TAG);
			}
			tag = modern;
		}
		// Space before the dot: otherwise rule mc26_legacy_block_state rewrites this call to itself.
		return NbtUtils .readBlockState(blocks, tag);
	}
}

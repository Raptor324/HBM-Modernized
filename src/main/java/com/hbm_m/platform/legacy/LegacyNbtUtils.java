package com.hbm_m.platform.legacy;

import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] {@link NbtUtils#readBlockState} liest seit DataVersion 5006 nur noch {@code id}/{@code properties}. Strukturdateien
 * (NBTStructure, DataVersion 1.20.1) und alte Block-Entity-Daten schreiben {@code Name}/{@code Properties}; ohne
 * Umbenennung wurde daraus Luft. Liest beide Formate (Regel {@code mc26_legacy_block_state}).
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
		// Leerzeichen vor dem Punkt: sonst schreibt die Regel mc26_legacy_block_state diesen Aufruf auf sich selbst um.
		return NbtUtils .readBlockState(blocks, tag);
	}
}

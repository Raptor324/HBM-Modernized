package com.hbm_m.platform.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/**
 * [26.x] Single-argument {@code ChunkPos} constructors from 1.21.1 ({@code BlockPos} or packed {@code long}).
 * Rule {@code mc26_chunkpos_ctor}.
 */
public final class ChunkPosCompat {

	private ChunkPosCompat() {}

	public static ChunkPos of(BlockPos pos) {
		return ChunkPos.containing(pos);
	}

	public static ChunkPos of(long packed) {
		return ChunkPos.unpack(packed);
	}

	public static ChunkPos of(int x, int z) {
		return new ChunkPos(x, z);
	}
}

package com.hbm_m.util;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * World accesses that never load a chunk.
 * <p>
 * For setRemoved/onChunkUnloaded and all network unregister paths: {@code level.getBlockState}/
 * {@code getBlockEntity} on an unloaded neighbor synchronously loads the chunk back -
 * when stopping the server or leaving the world the process hangs. {@code getChunkNow}
 * only returns already fully loaded chunks (always null off the server main thread).
 */
public final class ChunkSafe {

    private ChunkSafe() {}

    /** true only if the chunk of {@code pos} is fully loaded - never loads it. */
    public static boolean isLoaded(@Nullable Level level, BlockPos pos) {
        return level != null && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    /** BlockState or null if the chunk is not loaded. */
    @Nullable
    public static BlockState getBlockState(@Nullable Level level, BlockPos pos) {
        return isLoaded(level, pos) ? level.getBlockState(pos) : null;
    }

    /** BlockEntity or null if the chunk is not loaded. */
    @Nullable
    public static BlockEntity getBlockEntity(@Nullable Level level, BlockPos pos) {
        return isLoaded(level, pos) ? level.getBlockEntity(pos) : null;
    }
}

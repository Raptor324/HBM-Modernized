package com.hbm_m.block.network;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.conveyor.MovingConveyorPackageEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * Package part of {@code api.hbm.conveyor.IEnterableBlock} ({@code canPackageEnter}/{@code onPackageEnter}). Blocks that
 * always return {@code false} for {@code canPackageEnter} in the original (splitter, partitioner) do not implement this
 * interface. {@code dir} is the face through which the package enters ({@code null} = unknown, {@code UP} when
 * falling in).
 */
public interface IEnterablePackageBlock {

    default boolean canPackageEnter(Level level, BlockPos pos, @Nullable Direction dir, MovingConveyorPackageEntity entity) {
        return true;
    }

    void onPackageEnter(Level level, BlockPos pos, MovingConveyorPackageEntity item);
}

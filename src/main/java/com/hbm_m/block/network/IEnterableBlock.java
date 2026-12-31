package com.hbm_m.block.network;

import com.hbm_m.entity.conveyor.MovingConveyorItemEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Port of {@code api.hbm.conveyor.IEnterableBlock} (1.7.10 Original). Blocks implementing this
 * (e.g. machine input slots) can absorb a {@link MovingConveyorItemEntity} that walks into them.
 * <p>
 * The package part of the original ({@code canPackageEnter}/{@code onPackageEnter} for {@code IConveyorPackage})
 * is in {@link IEnterablePackageBlock}; blocks that reject packages in the original do not implement it.
 */
public interface IEnterableBlock {
    default void onItemEnter(Level level, BlockPos pos, MovingConveyorItemEntity item) {
        onItemEnter(level, pos, null, item);
    }

    default void onItemEnter(Level level, BlockPos pos, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction dir, MovingConveyorItemEntity item) {
        onItemEnter(level, pos, item);
    }

    /**
     * 1:1 {@code canItemEnter}: {@code dir} is the face of the block through which the item enters
     * ({@code null} = {@code ForgeDirection.UNKNOWN}); falling in from above is {@code UP}.
     */
    default boolean canItemEnter(Level level, BlockPos pos, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction dir, MovingConveyorItemEntity item) {
        return true;
    }
}

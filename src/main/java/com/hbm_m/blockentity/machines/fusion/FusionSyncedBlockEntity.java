package com.hbm_m.blockentity.machines.fusion;

import com.hbm_m.api.network.NodeNet;
import com.hbm_m.blockentity.BaseHbmBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Common base for fusion BlockEntities without an inventory
 * (Original: {@code TileEntityLoadedBase} - likewise only "am I loaded?" plus
 * bundled sync packets via {@code networkPackNT}).
 */
public abstract class FusionSyncedBlockEntity extends BaseHbmBlockEntity implements NodeNet.ILoadedEntry {

    protected FusionSyncedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Original: {@code TileEntityLoadedBase#isLoaded} - protects the networks from zombie members. */
    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    /** Original: {@code networkPackNT(...)} - here via the vanilla BlockEntity update path. */
    protected void sendUpdateToClient() {
        if (level != null && !level.isClientSide && !isRemoved()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }
}

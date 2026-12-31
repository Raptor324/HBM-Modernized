package com.hbm_m.block.machines.rbmk;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.rbmk.RBMKAutoloaderBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Automated crane-arm that loads/unloads fuel rods from adjacent RBMK columns. */
public class RBMKAutoloaderBlock extends RBMKColumnBlock {

    public static final int FILLERS = 8;

    @Override
    protected int fillerCount(Level level) {
        return FILLERS;
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        for (int i = 1; i <= FILLERS; i++) {
            BlockPos cell = pos.above(i);
            if (level.isOutsideBuildHeight(cell) || !level.getBlockState(cell).canBeReplaced()) return null;
        }
        return super.getStateForPlacement(context);
    }

    public RBMKAutoloaderBlock(Properties props) { super(props); }

    @Nullable @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RBMKAutoloaderBlockEntity(pos, state);
    }

    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        // 1:1 with 1.7.10 RBMKAutoloader: extends BlockDummyable (not RBMKBase), so no DODD overlay.
    }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.RBMK_AUTOLOADER_BE.get(), RBMKAutoloaderBlockEntity::tick);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<RBMKAutoloaderBlock> CODEC = simpleCodec(RBMKAutoloaderBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

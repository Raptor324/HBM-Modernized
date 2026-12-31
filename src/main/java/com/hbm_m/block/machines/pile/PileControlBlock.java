package com.hbm_m.block.machines.pile;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.pile.PileControlBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Port of {@code BlockPileDevice} with {@code BLOCK_META_CONTROL} (1.7.10): the
 * control rod drive.
 *
 * <p>It belongs on top of a control channel. Redstone at its front pulls the rod; dropping
 * the signal inserts it. The hand drill acts straight down through it onto the
 * channel.</p>
 */
public class PileControlBlock extends PileDeviceBlock {

    public PileControlBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PileControlBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PILE_CONTROL_BE.get(),
                (lvl, pos, st, be) -> PileControlBlockEntity.tick(lvl, pos, st, (PileControlBlockEntity) be));
    }

    @Override
    protected InteractionResult interact(BlockState state, Level level, BlockPos pos,
                                         Player player, InteractionHand hand, BlockHitResult hit) {
        // Original: on the control rod drive, the drill reaches straight down through it.
        return passDrillThrough(state, level, pos, player, hand, true);
    }
    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PileControlBlock> CODEC = simpleCodec(PileControlBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

package com.hbm_m.block.machines.pile;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.pile.PileLoaderBlockEntity;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Port of {@code BlockPileDevice} with {@code BLOCK_META_LOADER} (1.7.10): the loader.
 *
 * <p>Right-clicking with a fuel rod inserts it; right-clicking with an empty hand pushes it
 * into the channel. The hand drill acts through the device onto the channel behind it.</p>
 */
public class PileLoaderBlock extends PileDeviceBlock {

    public PileLoaderBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PileLoaderBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PILE_LOADER_BE.get(),
                (lvl, pos, st, be) -> PileLoaderBlockEntity.tick(lvl, pos, st, (PileLoaderBlockEntity) be));
    }

    @Override
    protected InteractionResult interact(BlockState state, Level level, BlockPos pos,
                                         Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);

        if (held.getItem() == ModItems.HAND_DRILL.get() || held.getItem() == ModItems.HAND_DRILL_DESH.get()) {
            return passDrillThrough(state, level, pos, player, hand, false);
        }

        if (level.isClientSide()) return InteractionResult.SUCCESS;

        if (level.getBlockEntity(pos) instanceof PileLoaderBlockEntity loader) {
            loader.tryInsert(held);
        }
        return InteractionResult.CONSUME;
    }
    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PileLoaderBlock> CODEC = simpleCodec(PileLoaderBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

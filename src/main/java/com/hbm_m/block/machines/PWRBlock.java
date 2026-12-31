package com.hbm_m.block.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.PWRBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 1:1 {@code BlockPWR} ({@code pwr_block}): the carrier block into which the controller transforms each part upon assembly.
 * It stores the part and the controller; breaking it returns the part and marks the reactor
 * disassembled. {@link #PORT} (original metadata 1) are the former ports - only they pass fluid,
 * inventory, and radio signals through to the controller. The outer shell is a CT texture that connects with other carriers and
 * the controller.
 */
public class PWRBlock extends BaseEntityBlock {

    public static final BooleanProperty PORT = BooleanProperty.create("port");

    public PWRBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(PORT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PORT);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PWRBlockEntity(pos, state); }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.PWR_BLOCK_BE.get(), PWRBlockEntity::serverTick);
    }

    /** Original: {@code getItemDropped} returns null. */
    @Override
    //? if < 1.21.1 {
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) { return ItemStack.EMPTY; }
    //?} else {
    /*public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) { return ItemStack.EMPTY; }
    *///?}

    /**
     * 1:1 {@code breakBlock}: the stored part is returned and the controller loses assembly. The
     * restoration runs deferred because a new block cannot be placed at the same position mid-removal.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && !level.isClientSide()
                && level.getBlockEntity(pos) instanceof PWRBlockEntity pwr && pwr.block != null) {

            Block restored = pwr.block;
            if (level.getBlockEntity(pwr.core) instanceof com.hbm_m.blockentity.machines.PWRControllerBlockEntity controller) {
                controller.setAssembled(false);
            }

            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                BlockPos target = pos.immutable();
                serverLevel.getServer().submit(() -> {
                    if (serverLevel.getBlockState(target).isAir()) serverLevel.setBlock(target, restored.defaultBlockState(), 3);
                });
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PWRBlock> CODEC = simpleCodec(PWRBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    *///?}
}

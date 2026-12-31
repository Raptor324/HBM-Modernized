package com.hbm_m.block.machines;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.TeslaBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * Port of {@code MachineTesla} (1.7.10, block ID {@code tesla}). No GUI, no orientation -
 * the coil operates as soon as power is supplied.
 */
public class TeslaBlock extends BaseEntityBlock {

    public TeslaBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED; // Coil and lightning bolts are drawn by TeslaRenderer (RenderTesla)
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TeslaBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.TESLA_BE.get(),
                (lvl, pos, st, be) -> TeslaBlockEntity.tick(lvl, pos, st, (TeslaBlockEntity) be));
    }
    //? if >= 1.21.1 {
    /*public static final com.mojang.serialization.MapCodec<TeslaBlock> CODEC = simpleCodec(TeslaBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() { return CODEC; }
    *///?}
}

package com.hbm_m.block.network.pneumatic;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.network.pneumatic.PneumoStorageExporterBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Port of {@code PneumoStorageExporter} (1.7.10). The exporter: pulls the requested items from the storage network.
 */
public class PneumoStorageExporterBlock extends PneumaticStorageBlockBase {

    public PneumoStorageExporterBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PneumoStorageExporterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PNEUMO_STORAGE_EXPORTER_BE.get(),
                (lvl, p, st, be) -> PneumoStorageExporterBlockEntity.tick(lvl, p, st, (PneumoStorageExporterBlockEntity) be));
    }

    /** audit10: Original PneumoStorageExporter.breakBlock - only from slot 9 onward (filters 0-8 are dummies). */
    @Override
    protected int spillFrom() {
        return 9;
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PneumoStorageExporterBlock> CODEC = simpleCodec(PneumoStorageExporterBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

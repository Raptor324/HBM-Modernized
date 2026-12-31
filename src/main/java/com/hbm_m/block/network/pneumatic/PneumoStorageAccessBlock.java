package com.hbm_m.block.network.pneumatic;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.network.pneumatic.PneumoStorageAccessBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Port of {@code PneumoStorageAccess} (1.7.10). The access terminal: shows everything within range in the network as a list.
 * The 6-way orientation ({@link #FACING}) only determines the front texture in the original - the tile does not read metadata.
 */
public class PneumoStorageAccessBlock extends PneumaticStorageBlockBase {

    /** Original metadata 0-5 from {@code BlockPistonBase.determineOrientation}; the side {@code meta == side} shows the front. */
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

    public PneumoStorageAccessBlock(Properties properties) {
        super(properties);
        // Original default metadata 0 = down
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.DOWN));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Original {@code onBlockPlacedBy}: {@code BlockPistonBase.determineOrientation}, front faces the player. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        net.minecraft.world.entity.player.Player player = context.getPlayer();
        if (player == null) return this.defaultBlockState();
        return this.defaultBlockState().setValue(FACING, determineOrientation(context.getClickedPos(), player));
    }

    /** 1:1 {@code BlockPistonBase.determineOrientation} (Augenhoehe = Fuesse + 1,82 wie {@code posY + 1.82 - yOffset}). */
    public static net.minecraft.core.Direction determineOrientation(BlockPos pos, net.minecraft.world.entity.LivingEntity player) {
        if (Math.abs((float) player.getX() - (float) pos.getX()) < 2.0F && Math.abs((float) player.getZ() - (float) pos.getZ()) < 2.0F) {
            double d0 = player.getY() + 1.82D;

            if (d0 - (double) pos.getY() > 2.0D) {
                return net.minecraft.core.Direction.UP;
            }

            if ((double) pos.getY() - d0 > 0.0D) {
                return net.minecraft.core.Direction.DOWN;
            }
        }

        int l = net.minecraft.util.Mth.floor((double) (player.getYRot() * 4.0F / 360.0F) + 0.5D) & 3;
        return l == 0 ? net.minecraft.core.Direction.NORTH : l == 1 ? net.minecraft.core.Direction.EAST
                : l == 2 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.WEST;
    }

    @Override
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PneumoStorageAccessBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PNEUMO_STORAGE_ACCESS_BE.get(),
                (lvl, p, st, be) -> PneumoStorageAccessBlockEntity.tick(lvl, p, st, (PneumoStorageAccessBlockEntity) be));
    }

    /** audit10: Original PneumoStorageAccess has no breakBlock - nothing drops when removed. */
    @Override
    protected boolean spillOnRemove(Level level, BlockPos pos) {
        return false;
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PneumoStorageAccessBlock> CODEC = simpleCodec(PneumoStorageAccessBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

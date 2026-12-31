package com.hbm_m.block.machines.icf;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.icf.ICFPhantomBlockEntity;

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
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code BlockICF} (1.7.10): the placeholder that makes up the assembled laser.
 *
 * <p>During assembly it replaces each laser component and stores which one it was in its
 * {@link ICFPhantomBlockEntity BlockEntity}. Breaking it drops the component back and marks the
 * whole laser as disassembled.</p>
 *
 * <p>{@link #PORT} distinguishes power ports from regular casing - they use their own texture and
 * are the points where energy enters.</p>
 *
 * <p>The outer shell connects seamlessly across block boundaries and also joins with the
 * controller block - a finished shell thus looks like a single piece rather than a pile of
 * cubes.</p>
 */
public class ICFPhantomBlock extends BaseEntityBlock {

    public static final BooleanProperty PORT = BooleanProperty.create("port");

    public ICFPhantomBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(PORT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PORT);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ICFPhantomBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.ICF_PHANTOM_BE.get(),
                (lvl, pos, st, be) -> ICFPhantomBlockEntity.tick(lvl, pos, st, (ICFPhantomBlockEntity) be));
    }

    /** Original: {@code getItemDropped} returns null - the placeholder itself never drops. */
    //? if < 1.21.1 {
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return ItemStack.EMPTY;
    }
    //?} else {
    /*@Override
    public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
        return ItemStack.EMPTY;
    }
    *///?}

    /**
     * 1:1 port of {@code breakBlock}: the stored component is returned and the laser is marked as
     * disassembled. All remaining placeholders detect this on their next tick check and dissolve as
     * well.
     *
     * <p>Restoring the block is scheduled as a deferred server task: a new block must not be placed
     * at the same position mid-removal.</p>
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        // Create/Sable are carrying the laser away with its NBT; restoring the part here would
        // leave a second copy of it at the old spot.
        if (state.getBlock() != newState.getBlock() && !level.isClientSide()
                && !com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()
                && level.getBlockEntity(pos) instanceof ICFPhantomBlockEntity phantom
                && phantom.getPart() != null) {

            ICFLaserPart restored = phantom.getPart();
            BlockPos corePos = phantom.getCorePos();

            if (corePos != null && level.getBlockEntity(corePos)
                    instanceof com.hbm_m.blockentity.machines.icf.ICFControllerBlockEntity controller) {
                controller.setAssembled(false);
            }

            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                BlockPos target = pos.immutable();
                serverLevel.getServer().submit(() -> {
                    if (serverLevel.getBlockState(target).isAir()) {
                        serverLevel.setBlock(target,
                                com.hbm_m.block.ModBlocks.icfLaserPart(restored).defaultBlockState(), 3);
                    }
                });
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<ICFPhantomBlock> CODEC = simpleCodec(ICFPhantomBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

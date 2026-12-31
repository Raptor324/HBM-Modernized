package com.hbm_m.block.machines.pile;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachinePWRControllerBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.pile.PileBaseBlockEntity;
import com.hbm_m.blockentity.machines.pile.PileCoreBlockEntity;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code BlockPile} (1.7.10): the building block of the assembled nuclear pile.
 *
 * <p>Every block in the pile is this single block; its role is stored in {@link #TYPE}. Exactly
 * one of them is the core and runs the simulation; all others only store where that core is
 * located. If any of them is broken, it reverts to a regular graphite brick and takes the core
 * down with it - so the pile collapses as a whole.</p>
 *
 * <p>The hand drill bores channels into it; see {@link PileCoreBlockEntity#drillChannel}. Used on
 * an existing channel entrance, it fills it back in.</p>
 *
 * <p>The surface connects across block boundaries: adjacent pile blocks merge into a continuous
 * brick wall, and channel openings align seamlessly. Top and bottom use a different texture pair
 * than the sides, control has its own top texture, and the core has its own wall texture - all
 * as in the original ({@code BlockPile.getFragments}).</p>
 */
public class PileBlock extends BaseEntityBlock {

    public static final EnumProperty<PileBlockType> TYPE = EnumProperty.create("type", PileBlockType.class);

    public PileBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(TYPE, PileBlockType.DUMMY));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(TYPE);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        // Original: {@code createNewTileEntity} decides based on the metadata value.
        if (state.getValue(TYPE) == PileBlockType.CORE) return new PileCoreBlockEntity(pos, state);
        return new PileBaseBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (state.getValue(TYPE) == PileBlockType.CORE) {
            return createTickerHelper(type, ModBlockEntities.PILE_CORE_BE.get(),
                    (lvl, pos, st, be) -> PileCoreBlockEntity.tick(lvl, pos, st, (PileCoreBlockEntity) be));
        }
        return createTickerHelper(type, ModBlockEntities.PILE_BASE_BE.get(),
                (lvl, pos, st, be) -> PileBaseBlockEntity.tick(lvl, pos, st, (PileBaseBlockEntity) be));
    }

    /** 1:1 port of {@code breakBlock}: a breach in the pile takes down the entire pile. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() == newState.getBlock()) {
            // Only the role changed (drilling) - do not tear anything down.
            super.onRemove(state, level, pos, newState, isMoving);
            return;
        }

        // Create/Sable are moving the pile with its NBT: tearing it down here would leave a copy
        // of it in graphite bricks at the old spot.
        if (!PileCoreBlockEntity.meltingDown && !level.isClientSide()
                && !com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) {
            BlockEntity tile = level.getBlockEntity(pos);

            if (tile instanceof PileCoreBlockEntity core) {
                core.destroy(level, pos);
            } else if (tile instanceof PileBaseBlockEntity pile) {
                PileCoreBlockEntity core = pile.getCore(level);
                if (core != null && !core.isRemoved()) {
                    core.destroy(level, core.getBlockPos());
                }
                if (pile.getCorePos() != null) {
                    level.setBlock(pos, ModBlocks.PILE_BRICK.get().defaultBlockState(), 3);
                }
            }
        }

        super.onRemove(state, level, pos, newState, isMoving);
    }

    /** The hand drill bores channels. Original: {@code onScrew} with {@code ToolType.HAND_DRILL}. */
    private InteractionResult drill(BlockState state, Level level, BlockPos pos, Player player,
                                    InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() != ModItems.HAND_DRILL.get() && held.getItem() != ModItems.HAND_DRILL_DESH.get()) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide()) return InteractionResult.SUCCESS;

        if (state.getValue(TYPE) == PileBlockType.CORE) {
            MachinePWRControllerBlock.sendError(level, pos, "Cannot intersect core", player);
            return InteractionResult.CONSUME;
        }

        BlockEntity tile = level.getBlockEntity(pos);
        if (tile instanceof PileBaseBlockEntity pile) {
            PileCoreBlockEntity core = pile.getCore(level);
            if (core != null) {
                Direction dir = hit.getDirection().getOpposite();
                if (core.drillChannel(level, pos, dir, player)) com.hbm_m.item.tool.ItemTooling.onScrewed(player, hand);
                return InteractionResult.CONSUME;
            }
        }

        MachinePWRControllerBlock.sendError(level, pos, "No core found", player);
        return InteractionResult.CONSUME;
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return drill(state, level, pos, player, hand, hit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return drill(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}
    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<PileBlock> CODEC = simpleCodec(PileBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

package com.hbm_m.block.machines.fusion;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code FusionHatch} (1.7.10).
 *
 * <p>The hatch has three distinct faces: tungsten block on top and bottom, the actual hatch
 * on the front, and the heater wall around the sides. Which side is the front is determined in
 * the original's {@code onBlockPlacedBy} from the player's look direction ({@code rotationYaw} ->
 * metadata 2-5). In the port, the block was a placeholder with no orientation that wore the
 * hatch texture on all six sides.</p>
 *
 * <p>As in the original: {@code setCreativeTab(null)} and {@code @Deprecated} - the hatch is a
 * legacy block and is no longer produced by any recipe, but remains so old worlds keep it.</p>
 */
public class FusionHatchBlock extends Block {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public FusionHatchBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Original: the hatch faces the player who places it.
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}

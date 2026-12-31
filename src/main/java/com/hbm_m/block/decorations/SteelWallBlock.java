package com.hbm_m.block.decorations;

import com.hbm_m.api.block.IToolable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 1:1 {@code DecoBlock} als {@code steel_wall}: Wandplatte 2px. {@code FACING} ist die Gegenrichtung der Meta
 * (Meta 2 = Suedwand -> Platte an Nordseite des Blocks mit Blick nach Sueden).
 */
public class SteelWallBlock extends Block implements IToolable {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    protected static final VoxelShape SHAPE_NORTH = Shapes.box(0.0, 0.0, 0.0, 1.0, 1.0, 2.0 / 16.0);
    protected static final VoxelShape SHAPE_SOUTH = Shapes.box(0.0, 0.0, 14.0 / 16.0, 1.0, 1.0, 1.0);
    protected static final VoxelShape SHAPE_WEST  = Shapes.box(0.0, 0.0, 0.0, 2.0 / 16.0, 1.0, 1.0);
    protected static final VoxelShape SHAPE_EAST  = Shapes.box(14.0 / 16.0, 0.0, 0.0, 1.0, 1.0, 1.0);

    public SteelWallBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction clicked = ctx.getClickedFace();
        // FACING = Seite, an der die Platte im Block liegt. An einer Wand muss sie an der
        // angeklickten Wand anliegen (Gegenrichtung der Klickflaeche), nicht frei auf der
        // abgewandten Seite schweben (Issue #276). Auf dem Boden: Seite, auf die man blickt.
        if (clicked.getAxis().isHorizontal()) {
            return defaultBlockState().setValue(FACING, clicked.getOpposite());
        }
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapeFor(state.getValue(FACING));
    }

    protected VoxelShape shapeFor(Direction facing) {
        return switch (facing) {
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }

    @Override
    public boolean onScrew(Level world, Player player, BlockPos pos, Direction side, float fX, float fY, float fZ, InteractionHand hand, ToolType tool) {
        if (tool != ToolType.SCREWDRIVER) return false;
        BlockState state = world.getBlockState(pos);
        Direction f = state.getValue(FACING);
        world.setBlock(pos, state.setValue(FACING, player.isShiftKeyDown() ? f.getCounterClockWise() : f.getClockWise()), 3);
        return true;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}

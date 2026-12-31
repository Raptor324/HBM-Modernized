package com.hbm_m.block.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Common base for machines that are a {@code BlockDummyable} in the original: they occupy
 * more than one block space, while all logic resides in the core.
 *
 * <p>This is not cosmetic. A machine's size determines how much space a setup requires
 * and where pipes and cables can connect - a heat exchanger with four diagonal port cells
 * is wired differently than a single block.</p>
 *
 * <p>The structure comes from {@link com.hbm_m.multiblock.DummyableStructureBuilder}, which
 * translates the original's {@code getDimensions()}, {@code getOffset()}, and {@code makeExtra()}
 * specifications. Subclasses provide them in {@link #defineStructure()}.</p>
 */
public abstract class DummyableMachineBlock extends BaseEntityBlock implements IMultiblockController {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private final MultiblockStructureHelper structureHelper;

    protected DummyableMachineBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(withDefaults(this.stateDefinition.any().setValue(FACING, Direction.NORTH)));
        this.structureHelper = defineStructure();
    }

    /** Builds the structure of this machine (called exactly once in the constructor). */
    protected abstract MultiblockStructureHelper defineStructure();

    /** Subclasses with additional state properties set their defaults here. */
    protected BlockState withDefaults(BlockState state) {
        return state;
    }

    @Override
    public MultiblockStructureHelper getStructureHelper() {
        return this.structureHelper;
    }

    @Override
    public PartRole getPartRole(BlockPos localOffset) {
        return structureHelper != null ? structureHelper.resolvePartRole(localOffset, this) : PartRole.DEFAULT;
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        VoxelShape master = getCustomMasterVoxelShape(state);
        if (master != null && !master.isEmpty()) return Shapes.empty(); // w16b: Kern mit bounding-Teilform
        MultiblockStructureHelper helper = getStructureHelper();
        if (helper != null && !helper.isFullBlock(helper.getControllerOffset(), state.getValue(FACING))) {
            return Shapes.empty();
        }
        return Shapes.block();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos pos) {
        return true;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter world, BlockPos pos) {
        return 0;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock()) && !level.isClientSide()) {
            BlockPos core = placeMultiblockStructure(level, pos, state);
            if (core != null) onStructurePlaced(level, core);
        }
    }

    /** Hook after building the structure (server only); {@code core} is the core position. */
    protected void onStructurePlaced(Level level, BlockPos core) {
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return super.canSurvive(state, level, pos) && canSurviveMultiblockPlacement(state, level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            if (level.getBlockEntity(pos) instanceof com.hbm_m.blockentity.BaseMachineBlockEntity machine) {
                machine.dropInventoryContents();
            }
            getStructureHelper().destroyStructure(level, pos, state.getValue(FACING));
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // w16b: only the block's own cell (original BlockDummyable); outline of the whole machine is drawn by MultiblockOutlineForge
        VoxelShape master = getCustomMasterVoxelShape(state);
        if (master != null && !master.isEmpty()) return MultiblockStructureHelper.cellShape(master, BlockPos.ZERO);
        MultiblockStructureHelper helper = getStructureHelper();
        return helper != null ? helper.getControllerCellShape(state.getValue(FACING)) : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // w16b: master shape (original bounding list) also applies to the core cell, just like the dummy cells
        VoxelShape master = getCustomMasterVoxelShape(state);
        if (master != null && !master.isEmpty()) return master;
        MultiblockStructureHelper helper = getStructureHelper();
        return helper != null
                ? helper.getSpecificCollisionShape(helper.getControllerOffset(), state.getValue(FACING))
                : Shapes.block();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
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

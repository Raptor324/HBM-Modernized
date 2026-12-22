package com.hbm_m.block.machines;

import java.util.Map;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineRefineryBlockEntity;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
//? if forge {
//?}


/**
 * Refinery - processes crude oil into various petroleum products.
 * Multiblock structure: 3x9x3 (9 слоёв по вертикали, сетка 3x3).
 */
import net.minecraft.world.level.Explosion;

public class MachineRefineryBlock extends BaseEntityBlock implements IMultiblockController, com.hbm_m.api.block.IToolable, com.hbm_m.interfaces.ILookOverlay {

    /** Original {@code onScrew}: Schweissbrenner repariert ueber {@code IRepairable.tryRepairMultiblock}. */
    @Override
    public boolean onScrew(Level world, Player player, BlockPos pos, net.minecraft.core.Direction side, float fX, float fY, float fZ, InteractionHand hand, com.hbm_m.api.block.IToolable.ToolType tool) {
        if (tool != com.hbm_m.api.block.IToolable.ToolType.TORCH) return false;
        return com.hbm_m.api.tile.IRepairable.tryRepairMultiblock(world, pos, player);
    }

    /**
     * Whether this machine has been blown up. Drives the model swap to the wrecked variant - the
     * original renders {@code *_exploded.obj} in its place - and is set from the block entity's
     * {@code explode()} / {@code repair()}.
     */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty EXPLODED =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("exploded");

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private final MultiblockStructureHelper structureHelper;

    public MachineRefineryBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(EXPLODED, false));
        this.structureHelper = defineStructure();
    }

    private static MultiblockStructureHelper defineStructure() {
        String[] base = {
            "UOU",
            "OCO",
            "UOU"
        };
        String[] layer = {
            "OOO",
            "OOO",
            "OOO"
        };

        Map<Character, PartRole> roleMap = Map.of(
                'C', PartRole.CONTROLLER,
                'O', PartRole.DEFAULT,
                'U', PartRole.UNIVERSAL_CONNECTOR
        );

        Map<Character, Supplier<BlockState>> symbolMap = Map.of();

        return MultiblockStructureHelper.createFromLayersWithRoles(
                new String[][] {
                        // Original getDimensions {8,0,1,1,1,1}: neun Lagen (Boden + 8)
                        base, layer, layer, layer, layer, layer, layer, layer, layer
                },
                symbolMap,
                () -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState(),
                roleMap,
                null,
                null
        );
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, EXPLODED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);

        if (!state.is(oldState.getBlock()) && !level.isClientSide()) {
            placeMultiblockStructure(level, pos, state);
        }
    }


    @Override
    public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return super.canSurvive(state, level, pos) && canSurviveMultiblockPlacement(state, level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && !level.isClientSide()) {
            Direction facing = state.getValue(FACING);

            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof com.hbm_m.blockentity.BaseMachineBlockEntity be) {
                be.dropInventoryContents();
            }

            structureHelper.destroyStructure(level, pos, facing);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    /**
     * Порт {@code MachineRefinery.printHook} → {@code IRepairable.addGenericOverlay}: список
     * материалов ремонта ("Repair with:"). Как и в оригинале, показывается ТОЛЬКО когда игрок
     * держит газовую горелку в главной руке и завод взорван; иначе HUD вообще не выводится.
     */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        com.hbm_m.api.tile.IRepairable.addGenericOverlay(guiGraphics, level, pos,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineRefineryBlockEntity(pos, state);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide());
        return openMenu(state, level, pos, player, hand, hit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide());
        return openMenu(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}

    private InteractionResult openMenu(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(EXPLODED)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            if (level.getBlockEntity(pos) instanceof MachineRefineryBlockEntity refinery) {
                if (refinery.hasExploded) {
                    return InteractionResult.PASS;
                }
                MenuRegistry.openExtendedMenu((ServerPlayer) player, refinery, buf -> buf.writeBlockPos(pos));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.REFINERY_BE.get(), MachineRefineryBlockEntity::tick);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // w16b: nur die Kernzelle (Klicks fallen nicht in fremde Zellen); Umriss der ganzen Maschine: MultiblockOutlineForge
        return structureHelper.getControllerCellShape(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return structureHelper.getSpecificCollisionShape(structureHelper.getControllerOffset(), state.getValue(FACING));
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        if (structureHelper.isFullBlock(structureHelper.getControllerOffset(), state.getValue(FACING))) {
            return Shapes.block();
        }
        return Shapes.empty();
    }

    // --- IMultiblockController ---

    @Override
    public MultiblockStructureHelper getStructureHelper() {
        return structureHelper;
    }

    @Override
    public PartRole getPartRole(BlockPos localOffset) {
        return structureHelper.resolvePartRole(localOffset, this);
    }

    /** audit10: Original findCore - Explosionen auf Teilzellen setzen ebenfalls den ganzen Aufbau in Brand. */
    @Override
    public boolean forwardPartExplosions() {
        return true;
    }

    /**
     * 1:1 port of {@code MachineRefinery.onBlockExploded}. A blast anywhere on the structure sets
     * the whole thing alight rather than knocking out a single block; a second blast on an already
     * burning refinery finishes it off.
     *
     * <p>Doing this with a bomblet zeta is the original's {@code achInferno}, which is the only
     * way that advancement can be earned.</p>
     */
    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof com.hbm_m.blockentity.machines.MachineRefineryBlockEntity core)) {
            super.onBlockExploded(state, level, pos, explosion);
            return;
        }

        // One explosion touches many blocks of the same machine; only the first one counts.
        if (core.lastExplosion == explosion) return;
        core.lastExplosion = explosion;

        if (core.hasExploded) {
            level.removeBlock(pos, false);
            return;
        }

        core.explode();

        if (explosion.getDirectSourceEntity() instanceof com.hbm_m.entity.projectile.EntityBombletZeta) {
            com.hbm_m.advancement.ModAdvancements.grantNearby(level,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 100D,
                    com.hbm_m.advancement.ModAdvancements.INFERNO);
        }
    }

    /** {@code canDropFromExplosion}: a bombed refinery leaves nothing to pick up. */
    @Override
    public boolean dropFromExplosion(Explosion explosion) {
        return false;
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineRefineryBlock> CODEC = simpleCodec(MachineRefineryBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
    // Verbatim port of the original MachineRefinery.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {1, 0, 1, Direction.EAST.get3DDataValue()},
            {1, 0, 1, Direction.SOUTH.get3DDataValue()},
            {1, 0, -1, Direction.EAST.get3DDataValue()},
            {1, 0, -1, Direction.NORTH.get3DDataValue()},
            {-1, 0, 1, Direction.WEST.get3DDataValue()},
            {-1, 0, 1, Direction.SOUTH.get3DDataValue()},
            {-1, 0, -1, Direction.WEST.get3DDataValue()},
            {-1, 0, -1, Direction.NORTH.get3DDataValue()}
        }, facing);
    }
}

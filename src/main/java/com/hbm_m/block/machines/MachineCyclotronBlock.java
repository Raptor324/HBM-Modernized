package com.hbm_m.block.machines;

import java.util.Map;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.block.UniversalMachinePartBlock;
import com.hbm_m.blockentity.machines.MachineCyclotronBlockEntity;
import com.hbm_m.interfaces.IMultiblockPart;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockSideTuples;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;
import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.sound.ModSounds;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.hbm_m.platform.LevelHooks;

public class MachineCyclotronBlock extends BaseEntityBlock implements IMultiblockController {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private final MultiblockStructureHelper structureHelper;

    public MachineCyclotronBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
        this.structureHelper = defineStructureNew();
    }

    private static MultiblockStructureHelper defineStructureNew() {
        // Original MachineCyclotron: 5x5x3, port cells (makeExtra) in the ring of the bottom layer
        String[] layer0 = {
            "OBBBO",
            "BOOOB",
            "BOCOB",
            "BOOOB",
            "OBBBO"
        };
        String[] layerSolid = {
            "OOOOO",
            "OOOOO",
            "OOOOO",
            "OOOOO",
            "OOOOO"
        };

        Map<Character, PartRole> roleMap = Map.of(
            'O', PartRole.DEFAULT,
            'B', PartRole.UNIVERSAL_CONNECTOR,
            'C', PartRole.CONTROLLER
        );

        Map<Character, Supplier<BlockState>> symbolMap = Map.of();

        Map<Character, boolean[]> energySideMap = Map.of(
            'B', MultiblockSideTuples.energy(true, true, true, true, true, false),
            'C', MultiblockSideTuples.energy(true, true, true, true, true, false)
        );
        Map<Character, boolean[]> fluidSideMap = Map.of(
            'B', MultiblockSideTuples.fluid(true, true, true, true, true, false),
            'C', MultiblockSideTuples.fluid(true, true, true, true, true, false)
        );

        return MultiblockStructureHelper.createFromLayersWithRolesAndSides(
            new String[][]{layer0, layerSolid, layerSolid}, // Original getDimensions {2,0,2,2,2,2}: drei Lagen
            symbolMap,
            () -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState(),
            roleMap,
            null,
            energySideMap,
            fluidSideMap
        );
    }

    /**
     * Legacy port worlds: the structure used to be 5x5x5, now 5x5x3 (original). The extra layers y+3/y+4 are not seen
     * by attemptAutoRepair (searches only within the new footprint). Remove them here - only part cells pointing to THIS core,
     * without cascading (runSafeRemove). The old footprint was point-symmetric around the core, so rotation does not matter.
     *
     * @return false if part of the old footprint is not yet loaded (retry later)
     */
    public static boolean removeLegacyCells(Level level, BlockPos core) {
        if (level.isClientSide()) return true;
        boolean[] complete = {true};
        MultiblockStructureHelper.runSafeRemove(() -> {
            for (int dy = 3; dy <= 4; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos p = core.offset(dx, dy, dz);
                        if (!level.isLoaded(p)) { complete[0] = false; continue; }
                        if (!(level.getBlockState(p).getBlock() instanceof UniversalMachinePartBlock)) continue;
                        BlockEntity be = level.getBlockEntity(p);
                        if (!(be instanceof IMultiblockPart part) || !core.equals(part.getControllerPos())) continue;
                        PartRole role = part.getPartRole();
                        if (role.canReceiveEnergy() || role.canSendEnergy()) {
                            com.hbm_m.api.energy.EnergySubscriptions.unsubscribeAll(be);
                        }
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        });
        return complete[0];
    }

    @Override
    public MultiblockStructureHelper getStructureHelper() {
        return this.structureHelper;
    }

    @Override
    public PartRole getPartRole(BlockPos localOffset) {
        if (structureHelper != null) {
            return structureHelper.resolvePartRole(localOffset, this);
        }
        return PartRole.DEFAULT;
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        MultiblockStructureHelper helper = getStructureHelper();
        if (helper != null && !helper.isFullBlock(helper.getControllerOffset(), state.getValue(FACING))) {
            return Shapes.empty();
        }
        return Shapes.block();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineCyclotronBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.CYCLOTRON_BE.get(), MachineCyclotronBlockEntity::tick);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock()) && !level.isClientSide()) {
            BlockPos core = placeMultiblockStructure(level, pos, state);
            if (core == null) {
                return;
            }
        }
    }


    @Override
    public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return super.canSurvive(state, level, pos) && canSurviveMultiblockPlacement(state, level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            com.hbm_m.block.MachineDrops.dropInventory(level, pos);
            removeLegacyCells(level, pos);
            getStructureHelper().destroyStructure(level, pos, state.getValue(FACING));
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && player.isShiftKeyDown()) return InteractionResult.PASS; // Original: sneaking on server returns false
        return openMenu(state, level, pos, player, hand, hit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player.isShiftKeyDown()) return InteractionResult.PASS; // Original: geschlichen auf dem Server false
        return openMenu(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}

    private InteractionResult openMenu(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide()) {
            BlockEntity entity = level.getBlockEntity(pos);

            // Шутливые заглушки (plugs) из оригинала: ПКМ шуточным предметом устанавливает
            // флаг в BE (порт MachineCyclotron#onBlockActivated), иначе открывается GUI
            if (hand == InteractionHand.MAIN_HAND && entity instanceof MachineCyclotronBlockEntity cyc) {
                ItemStack held = player.getItemInHand(hand);
                if (!held.isEmpty()) {
                    for (int i = 0; i < 4; i++) {
                        Item plugItem = MachineCyclotronBlockEntity.getItemForPlug(i);
                        if (plugItem != null && held.getItem() == plugItem && !cyc.getPlug(i)) {
                            held.shrink(1);
                            cyc.setPlug(i);
                            LevelHooks.playSound(level, pos, ModSounds.UPGRADE_PLUG.get(),
                                    SoundSource.BLOCKS, 1.5F, 1.0F);
                            return InteractionResult.sidedSuccess(false);
                        }
                    }
                }
            }

            if (entity instanceof MenuProvider menuProvider) {
                MenuRegistry.openExtendedMenu((ServerPlayer) player, menuProvider, buf -> buf.writeBlockPos(pos));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // w16b: core cell only (per-cell raycast like original); full machine outline: MultiblockOutlineForge
        MultiblockStructureHelper helper = getStructureHelper();
        if (helper != null) {
            return helper.getControllerCellShape(state.getValue(FACING));
        }
        return Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        MultiblockStructureHelper helper = getStructureHelper();
        if (helper != null) {
            return helper.getSpecificPartShape(helper.getControllerOffset(), state.getValue(FACING));
        }
        return Shapes.block();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED; // Plugs and lettering are rendered by CyclotronRenderer (RenderCyclotron)
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineCyclotronBlock> CODEC = simpleCodec(MachineCyclotronBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    // Verbatim port of the original MachineCyclotron.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {2, 0, 1, Direction.EAST.get3DDataValue()},
            {2, 0, 0, Direction.EAST.get3DDataValue()},
            {2, 0, -1, Direction.EAST.get3DDataValue()},
            {-2, 0, 1, Direction.WEST.get3DDataValue()},
            {-2, 0, 0, Direction.WEST.get3DDataValue()},
            {-2, 0, -1, Direction.WEST.get3DDataValue()},
            {1, 0, 2, Direction.SOUTH.get3DDataValue()},
            {0, 0, 2, Direction.SOUTH.get3DDataValue()},
            {-1, 0, 2, Direction.SOUTH.get3DDataValue()},
            {1, 0, -2, Direction.NORTH.get3DDataValue()},
            {0, 0, -2, Direction.NORTH.get3DDataValue()},
            {-1, 0, -2, Direction.NORTH.get3DDataValue()}
        }, facing);
    }
}

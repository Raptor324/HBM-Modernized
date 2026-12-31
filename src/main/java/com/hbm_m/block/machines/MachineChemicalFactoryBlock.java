package com.hbm_m.block.machines;

import java.util.Map;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineChemicalFactoryBlockEntity;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockSideTuples;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.multiblock.PartRole;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
//? if forge {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
//?}
import dev.architectury.registry.menu.MenuRegistry;

public class MachineChemicalFactoryBlock extends BaseEntityBlock implements IMultiblockController, com.hbm_m.interfaces.ILookOverlay {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Рама видима, когда над верхним поясом структуры стоят блоки (хелпер {{@code MultiblockFrameHelper}}). */
    public static final BooleanProperty FRAME = BooleanProperty.create("frame");
    private final MultiblockStructureHelper structureHelper;

    public MachineChemicalFactoryBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(FRAME, false));
        this.structureHelper = defineStructureNew();
    }

    private static MultiblockStructureHelper defineStructureNew() {
        // GIT MachineChemicalFactory: 5×5×5 + ring proxies at y=0 and y=2 side rows
        String[] layer0 = {
            "BBBBB",
            "BOOOB",
            "BOCOB",
            "BOOOB",
            "BBBBB"
        };
        String[] layer1 = {
            "OOOOO",
            "OOOOO",
            "OOOOO",
            "OOOOO",
            "OOOOO"
        };
        String[] layer2 = {
            "BOOOB",
            "BOOOB",
            "BOOOB",
            "BOOOB",
            "BOOOB"
        };

        Map<Character, PartRole> roleMap = Map.of(
            'C', PartRole.CONTROLLER,
            'O', PartRole.DEFAULT,
            'B', PartRole.UNIVERSAL_CONNECTOR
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
            new String[][]{layer0, layer1, layer2},
            symbolMap,
            () -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState(),
            roleMap,
            null,
            energySideMap,
            fluidSideMap
        );
    }

    @Override
    public MultiblockStructureHelper getStructureHelper() {
        return structureHelper;
    }

    @Override
    public PartRole getPartRole(BlockPos localOffset) {
        return structureHelper.resolvePartRole(localOffset, this);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock()) && !level.isClientSide()) {
            BlockPos core = placeMultiblockStructure(level, pos, state);
            if (core == null) {
                return;
            }
            if (level.getBlockEntity(core) instanceof com.hbm_m.interfaces.IFrameSupportable be) {
                be.checkForFrame();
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
            structureHelper.destroyStructure(level, pos, state.getValue(FACING));
            if (level.getBlockEntity(pos) instanceof com.hbm_m.blockentity.BaseMachineBlockEntity machine) {
                machine.dropInventoryContents();
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // w16b: only the core cell (per-cell raycast like original); outline of the whole machine: MultiblockOutlineForge
        return structureHelper.getControllerCellShape(state.getValue(FACING));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        // Original RenderChemicalFactory (BER)
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FRAME);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /**
     * Порт {@code MachineChemicalFactory.printHook} (охлаждающие порты): зелёная подача воды и
     * красный выход отработанного пара — как в оригинале, только имена жидкостей. Отличие от
     * оригинала: там строки показывались лишь при взгляде на блок рядом с портом, а строка
     * "Recipe field [n]" — у IO-портов; порт делегирует HUD частей контроллеру без позиции
     * взгляда, поэтому охлаждающие строки показываются всегда, а IO-строка опущена.
     */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MachineChemicalFactoryBlockEntity chemfac)) return;

        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();
        text.add(net.minecraft.network.chat.Component.literal("-> ").withStyle(net.minecraft.ChatFormatting.GREEN)
                .append(net.minecraft.network.chat.Component.literal("")
                        .append(com.hbm_m.inventory.fluid.FluidType.forFluid(chemfac.getWaterTank().getTankType()).getLocalizedName())
                        .withStyle(net.minecraft.ChatFormatting.WHITE)));
        text.add(net.minecraft.network.chat.Component.literal("<- ").withStyle(net.minecraft.ChatFormatting.RED)
                .append(net.minecraft.network.chat.Component.literal("")
                        .append(com.hbm_m.inventory.fluid.FluidType.forFluid(chemfac.getSpentSteamTank().getTankType()).getLocalizedName())
                        .withStyle(net.minecraft.ChatFormatting.WHITE)));
        com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineChemicalFactoryBlockEntity(pos, state);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide()); // Original standardOpenBehavior: returns true without GUI when sneaking
        return openMenu(state, level, pos, player, hand, hit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide()); // Original standardOpenBehavior: geschlichen true ohne GUI
        return openMenu(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}

    private InteractionResult openMenu(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MenuProvider menu) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, menu, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.CHEMICAL_FACTORY_BE.get(), MachineChemicalFactoryBlockEntity::tick);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineChemicalFactoryBlock> CODEC = simpleCodec(MachineChemicalFactoryBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    /** Original {@code addInformation}: {@code addStandardInfo} (Umschalttaste zeigt {@code .desc}). */
    @Override
    //? if < 1.21.1 {
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<net.minecraft.network.chat.Component> list, net.minecraft.world.item.TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, java.util.List<net.minecraft.network.chat.Component> list, net.minecraft.world.item.TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }
    // Verbatim port of the original MachineChemicalFactory.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {-2, 0, -2, Direction.WEST.get3DDataValue()},
            {-2, 0, -2, Direction.NORTH.get3DDataValue()},
            {-1, 0, -2, Direction.NORTH.get3DDataValue()},
            {0, 0, -2, Direction.NORTH.get3DDataValue()},
            {1, 0, -2, Direction.NORTH.get3DDataValue()},
            {2, 0, -2, Direction.NORTH.get3DDataValue()},
            {2, 0, -2, Direction.EAST.get3DDataValue()},
            {-2, 0, -1, Direction.WEST.get3DDataValue()},
            {2, 0, -1, Direction.EAST.get3DDataValue()},
            {-2, 0, 0, Direction.WEST.get3DDataValue()},
            {2, 0, 0, Direction.EAST.get3DDataValue()},
            {-2, 0, 1, Direction.WEST.get3DDataValue()},
            {2, 0, 1, Direction.EAST.get3DDataValue()},
            {-2, 0, 2, Direction.WEST.get3DDataValue()},
            {-2, 0, 2, Direction.SOUTH.get3DDataValue()},
            {-1, 0, 2, Direction.SOUTH.get3DDataValue()},
            {0, 0, 2, Direction.SOUTH.get3DDataValue()},
            {1, 0, 2, Direction.SOUTH.get3DDataValue()},
            {2, 0, 2, Direction.SOUTH.get3DDataValue()},
            {2, 0, 2, Direction.EAST.get3DDataValue()},
            {-2, 2, -2, Direction.UP.get3DDataValue()},
            {-2, 2, -1, Direction.UP.get3DDataValue()},
            {-2, 2, 0, Direction.UP.get3DDataValue()},
            {-2, 2, 1, Direction.UP.get3DDataValue()},
            {-2, 2, 2, Direction.UP.get3DDataValue()},
            {2, 2, -2, Direction.UP.get3DDataValue()},
            {2, 2, -1, Direction.UP.get3DDataValue()},
            {2, 2, 0, Direction.UP.get3DDataValue()},
            {2, 2, 1, Direction.UP.get3DDataValue()},
            {2, 2, 2, Direction.UP.get3DDataValue()}
        }, facing);
    }
}

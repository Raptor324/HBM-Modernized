package com.hbm_m.block.machines;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.IPersistentNBT;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.platform.PlatformHooks;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.item.Item;
import com.hbm_m.platform.StackNbt;

/**
 * Small single-block fluid barrel (no multiblock structure — same full-cube hitbox as the
 * decorative {@code CrtBlock} family it replaces for the functional iron/steel variants).
 * Fluid connects on all 6 sides with no restriction (the {@code MachineFluidTankBlockEntity}
 * logic it reuses only restricts sides when a multiblock explicitly sets them).
 * <p>
 * Parametrized by a BlockEntity factory + type supplier so each capacity variant (iron/steel)
 * can share this single Block class.
 */
public class BarrelTankBlock extends BaseEntityBlock
        implements com.hbm_m.interfaces.IMultiblockController, com.hbm_m.block.IPersistentInfoProvider {

    // Dieselbe Eigenschaft wie die Mehrblock-Helfer (HorizontalDirectionalBlock.FACING): ab 1.21 vergleicht
    // der Blockzustand Eigenschaften per Identitaet, eine eigene "facing"-Instanz liesse getValue scheitern.
    public static final DirectionProperty FACING = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

    /** w16b: Original BlockFluidBarrel.setBlockBoundsBasedOnState: 2/16 .. 14/16 (Einzelfass). */
    private static final VoxelShape SHAPE = Shapes.box(0.125D, 0, 0.125D, 0.875D, 1, 0.875D);

    /**
     * Die meisten Faesser sind Einzelbloecke; der Orbus ist im Original ein Multiblock. Steht hier
     * eine Struktur, verhaelt sich der Block wie ein {@link DummyableMachineBlock} - sonst bleibt
     * alles wie bisher.
     */
    @Nullable
    private final com.hbm_m.multiblock.MultiblockStructureHelper structureHelper;

    private final BiFunction<BlockPos, BlockState, ? extends MachineFluidTankBlockEntity> beFactory;
    private final Supplier<BlockEntityType<? extends MachineFluidTankBlockEntity>> beTypeSupplier;
    @Nullable
    private final TooltipInfo tooltipInfo;

    /**
     * Static fluid-storage-capability summary shown as an item tooltip, matching the original
     * mod's per-material barrel info panel (capacity + hot/corrosive/highly-corrosive/antimatter
     * storage permissions). Declared statically here (rather than read off a live BlockEntity)
     * so it also shows up on the item in inventory/JEI, before the block is ever placed.
     */
    public record TooltipInfo(int capacityMb, boolean canStoreHot, @Nullable Boolean canStoreCorrosive,
                              @Nullable Boolean canStoreHighlyCorrosive, boolean canStoreAntimatter,
                              boolean leaky) {
        public TooltipInfo(int capacityMb, boolean canStoreHot, boolean canStoreCorrosive,
                           boolean canStoreHighlyCorrosive, boolean canStoreAntimatter) {
            this(capacityMb, canStoreHot, canStoreCorrosive, canStoreHighlyCorrosive, canStoreAntimatter, false);
        }
    }

    public BarrelTankBlock(Properties properties,
                           BiFunction<BlockPos, BlockState, ? extends MachineFluidTankBlockEntity> beFactory,
                           Supplier<BlockEntityType<? extends MachineFluidTankBlockEntity>> beTypeSupplier) {
        this(properties, beFactory, beTypeSupplier, null);
    }

    public BarrelTankBlock(Properties properties,
                           BiFunction<BlockPos, BlockState, ? extends MachineFluidTankBlockEntity> beFactory,
                           Supplier<BlockEntityType<? extends MachineFluidTankBlockEntity>> beTypeSupplier,
                           @Nullable TooltipInfo tooltipInfo) {
        this(properties, beFactory, beTypeSupplier, tooltipInfo, null);
    }

    public BarrelTankBlock(Properties properties,
                           BiFunction<BlockPos, BlockState, ? extends MachineFluidTankBlockEntity> beFactory,
                           Supplier<BlockEntityType<? extends MachineFluidTankBlockEntity>> beTypeSupplier,
                           @Nullable TooltipInfo tooltipInfo,
                           @Nullable Supplier<com.hbm_m.multiblock.MultiblockStructureHelper> structure) {
        super(properties);
        this.beFactory = beFactory;
        this.beTypeSupplier = beTypeSupplier;
        this.tooltipInfo = tooltipInfo;
        this.structureHelper = structure == null ? null : structure.get();
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    // ── Mehrblock, sofern eine Struktur mitgegeben wurde ──

    @Override
    public com.hbm_m.multiblock.MultiblockStructureHelper getStructureHelper() {
        return this.structureHelper;
    }

    @Override
    public com.hbm_m.multiblock.PartRole getPartRole(BlockPos localOffset) {
        return structureHelper != null
                ? structureHelper.resolvePartRole(localOffset, this)
                : com.hbm_m.multiblock.PartRole.DEFAULT;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (structureHelper != null && !state.is(oldState.getBlock()) && !level.isClientSide()) {
            placeMultiblockStructure(level, pos, state);
        }
    }

    @Override
    public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        if (!super.canSurvive(state, level, pos)) return false;
        return structureHelper == null || canSurviveMultiblockPlacement(state, level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            // Паритет NEXT BlockEntityMachineBase.preRemoveSideEffects -> spillInventory:
            // при разрушении бочки содержимое слотов выбрасывается в мир. НЕ через setRemoved -
            // BaseHbmBlockEntity.dropInventory: ваниль зовёт setRemoved и при выгрузке чанка (дюп).
            if (level.getBlockEntity(pos) instanceof MachineFluidTankBlockEntity tank) {
                tank.dropInventory();
            }
            if (structureHelper != null) {
                structureHelper.destroyStructure(level, pos, state.getValue(FACING));
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    //? if < 1.21.1 {
    @Override
    public void appendHoverText(@NotNull ItemStack stack, @Nullable BlockGetter level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
    //?} else {
    /*@Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull Item.TooltipContext ctx, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        super.appendHoverText(stack, ctx, tooltip, flag);
    *///?}
        if (tooltipInfo == null) return;

        // Паритет NEXT BarrelBlockItem: ёмкость с группировкой разрядов (String.format("%,d")).
        tooltip.add(Component.translatable("tooltip.hbm_m.barrel.capacity", String.format("%,d", tooltipInfo.capacityMb()))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(storageLine(tooltipInfo.canStoreHot(), "tooltip.hbm_m.barrel.hot"));
        if (tooltipInfo.canStoreCorrosive() != null) {
            tooltip.add(storageLine(tooltipInfo.canStoreCorrosive(), "tooltip.hbm_m.barrel.corrosive"));
        }
        if (tooltipInfo.canStoreHighlyCorrosive() != null) {
            tooltip.add(storageLine(tooltipInfo.canStoreHighlyCorrosive(), "tooltip.hbm_m.barrel.highly_corrosive"));
        }
        tooltip.add(storageLine(tooltipInfo.canStoreAntimatter(), "tooltip.hbm_m.barrel.antimatter"));
        if (tooltipInfo.leaky()) {
            tooltip.add(Component.translatable("tooltip.hbm_m.barrel.leaky").withStyle(ChatFormatting.RED));
        }
    }

    private static Component storageLine(boolean can, String baseKey) {
        String key = can ? baseKey + ".yes" : baseKey + ".no";
        return Component.translatable(key).withStyle(can ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(@NotNull BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return structureHelper != null
                ? structureHelper.getSpecificPartShape(structureHelper.getControllerOffset(), state.getValue(FACING))
                : SHAPE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        // w16b: Mehrblock - nur die Kernzelle (Umriss der ganzen Maschine: MultiblockOutlineForge)
        return structureHelper != null
                ? structureHelper.getControllerCellShape(state.getValue(FACING))
                : SHAPE;
    }

    @Override
    public RenderShape getRenderShape(@NotNull BlockState state) {
        // Orbus und Grosstank zeichnet TankRenderers komplett (RenderOrbus/RenderBigAssTank); Faesser behalten das Blockmodell.
        if (this == com.hbm_m.block.ModBlocks.ORBUS.get() || this == com.hbm_m.block.ModBlocks.MACHINE_BIGASSTANK.get()) {
            return RenderShape.ENTITYBLOCK_ANIMATED;
        }
        return RenderShape.MODEL;
    }

    // ------- Компаратор (порт BlockFluidBarrel.Functional.hasAnalogOutputSignal) 

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        BlockEntity te = level.getBlockEntity(pos);
        return te instanceof MachineFluidTankBlockEntity tank ? tank.getComparatorPower() : 0;
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand, @NotNull BlockHitResult hit) {
        return hbmOnUse(state, level, pos, player, hand, hit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        return hbmOnUse(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}

    private InteractionResult hbmOnUse(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand, @NotNull BlockHitResult hit) {
        // Original BlockFluidBarrel: geschlichen keine GUI; der Identifikator (doesSneakBypassUse) stellt dann im useOn die Sorte
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (player.getItemInHand(hand).getItem() instanceof com.hbm_m.item.liquids.FluidIdentifierItem) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }

        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof MachineFluidTankBlockEntity tank)) {
            return InteractionResult.PASS;
        }

        MenuRegistry.openExtendedMenu((ServerPlayer) player, tank, buf -> buf.writeBlockPos(pos));
        return InteractionResult.sidedSuccess(false);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return beFactory.apply(pos, state);
    }


    /**
     * 1:1 порт {@code BlockFluidBarrel.getDrops} → {@code IPersistentNBT.getDrops}:
     * дропнутая бочка несёт {@code persistent}-тег с жидкостью.
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        BlockEntity be = builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        if (be instanceof IPersistentNBT persistent) {
            ItemStack stack = new ItemStack(this.asItem());
            CompoundTag data = new CompoundTag();
            persistent.writeNBT(data);
            if (!data.isEmpty()) {
                StackNbt.set(stack, data);
            }
            return List.of(stack);
        }
        return super.getDrops(state, builder);
    }

    /**
     * Порт {@code BlockFluidBarrel.appendPersistentInfo} (NEXT {@code IPersistentInfoProvider}):
     * дропнутая бочка показывает "x/y mB <жидкость>" из persistent-тега (ёмкость из tank_max,
     * который writeNBT кладёт именно для этой строки). Проводка — из
     * {@link com.hbm_m.item.PersistentInfoBlockItem} через instanceof-гейт на блок.
     */
    @Override
    public void addInformation(ItemStack stack, CompoundTag persistentTag, @Nullable Level level, List<Component> list, TooltipFlag flag) {
        com.hbm_m.inventory.fluid.tank.FluidTank tank = new com.hbm_m.inventory.fluid.tank.FluidTank(
                com.hbm_m.inventory.fluid.ModFluids.NONE.getSource(),
                persistentTag.contains("tank_max") ? persistentTag.getInt("tank_max") : 0);
        tank.readFromNBT(persistentTag, "tank");
        com.hbm_m.inventory.fluid.FluidType type = com.hbm_m.inventory.fluid.FluidType.forFluid(tank.getTankType());
        list.add(Component.literal(tank.getFill() + "/" + tank.getMaxFill() + "mB ")
                .append(type.getLocalizedName())
                .withStyle(ChatFormatting.YELLOW));
    }

    /**
     * Порт {@code BlockFluidBarrel.onBlockPlacedBy} → {@code IPersistentNBT.restoreData}.
     */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        CompoundTag tag = StackNbt.copy(stack);
        if (tag == null || !tag.contains(IPersistentNBT.NBT_PERSISTENT_KEY)) return;
        if (level.getBlockEntity(pos) instanceof IPersistentNBT persistent) {
            persistent.readNBT(tag);
            // NBT (тип бочки) восстановлен после постановки: обновляем трубы-соседи,
            // чей пересчёт при установке видел ещё пустую бочку.
            com.hbm_m.block.machines.FluidDuctBlock.refreshAdjacentDucts(level, pos);
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return createTickerHelper(type, beTypeSupplier.get(), MachineFluidTankBlockEntity::tick);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<BarrelTankBlock> CODEC = simpleCodec(props -> new BarrelTankBlock(props, com.hbm_m.blockentity.machines.BarrelIronBlockEntity::new, () -> com.hbm_m.blockentity.ModBlockEntities.BARREL_IRON_BE.get()));

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}

    // Verbatim port of the original MachineBigAssTank.getAllPorts and MachineOrbus.getAllPorts:
    // this block class serves both multiblocks (machine_bigasstank / orbus), discriminated by the
    // stored BE-type supplier; plain barrels have no structure helper and never reach the
    // placement-highlight port query.
    @Override
    public int[][] getAllPorts(Direction facing) {
        BlockEntityType<? extends MachineFluidTankBlockEntity> beType = this.beTypeSupplier.get();
        if (beType == com.hbm_m.blockentity.ModBlockEntities.ORBUS_BE.get()) {
            return rotatePorts(new int[][] {
                {0, 0, -1, Direction.DOWN.get3DDataValue()},
                {0, 0, 0, Direction.DOWN.get3DDataValue()},
                {1, 0, -1, Direction.DOWN.get3DDataValue()},
                {1, 0, 0, Direction.DOWN.get3DDataValue()},
                {0, 4, -1, Direction.UP.get3DDataValue()},
                {0, 4, 0, Direction.UP.get3DDataValue()},
                {1, 4, -1, Direction.UP.get3DDataValue()},
                {1, 4, 0, Direction.UP.get3DDataValue()}
            }, facing);
        }
        if (beType == com.hbm_m.blockentity.ModBlockEntities.BIGASSTANK_BE.get()) {
            return rotatePorts(new int[][] {
                {0, 0, 6, Direction.SOUTH.get3DDataValue()},
                {0, 0, -6, Direction.NORTH.get3DDataValue()}
            }, facing);
        }
        return com.hbm_m.interfaces.IMultiblockController.super.getAllPorts(facing);
    }
}

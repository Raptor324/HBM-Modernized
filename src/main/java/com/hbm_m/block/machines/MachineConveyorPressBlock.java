package com.hbm_m.block.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineConveyorPressBlockEntity;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Conveyor Press - single-block port (see class comment in
 * {@link MachineConveyorPressBlockEntity} for scope decisions). No GUI: right-click with a
 * stamp installs it, right-click with a screwdriver removes it again (1:1 from
 * original {@code onBlockActivated}/{@code onScrew}).
 */
public class MachineConveyorPressBlock extends com.hbm_m.block.machines.DummyableMachineBlock
        implements com.hbm_m.block.network.IConveyorBelt, com.hbm_m.interfaces.ILookOverlay {

    /**
     * 1:1 port of {@code MachineConveyorPress} (1.7.10): three blocks tall
     * ({@code getDimensions {2,0,0,0,0,0}}), and the <b>top surface is itself a conveyor belt</b>.
     *
     * <p>That is the purpose of the machine: items pass through on top and are pressed on the
     * fly - it is placed inline in a conveyor line instead of being filled manually.</p>
     */
    @Override
    protected com.hbm_m.multiblock.MultiblockStructureHelper defineStructure() {
        return com.hbm_m.multiblock.DummyableStructureBuilder.create()
                .box(2, 0, 0, 0, 0, 0)
                .placementOffset(0)
                .build(() -> com.hbm_m.block.ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    // ── Conveyor belt on the top surface ──

    /** 1:1: an item stays only on top of the press, not beside it. */
    @Override
    public boolean canItemStay(Level level, BlockPos pos, net.minecraft.world.phys.Vec3 itemPos) {
        if (level.getBlockState(pos.below()).getBlock() == this
                || level.getBlockEntity(pos.below()) instanceof MachineConveyorPressBlockEntity) {
            return true;
        }
        if (level.getBlockState(pos).getBlock() == this
                || level.getBlockEntity(pos) instanceof MachineConveyorPressBlockEntity) {
            return itemPos.y >= pos.getY() + 1.0 && itemPos.y <= pos.getY() + 1.5;
        }
        return false;
    }

    @Override
    public net.minecraft.world.phys.Vec3 getTravelLocation(Level level, BlockPos pos,
            net.minecraft.world.phys.Vec3 itemPos, double speed) {

        Direction dir = travelDirection(level, pos);
        net.minecraft.world.phys.Vec3 snap = getClosestSnappingPosition(level, pos, itemPos);
        net.minecraft.world.phys.Vec3 dest = new net.minecraft.world.phys.Vec3(
                snap.x - dir.getStepX() * speed, snap.y - dir.getStepY() * speed, snap.z - dir.getStepZ() * speed);

        net.minecraft.world.phys.Vec3 motion = dest.subtract(itemPos);
        double len = motion.length();
        if (len < 1.0E-6D) return itemPos;

        return itemPos.add(motion.scale(speed / len));
    }

    @Override
    public net.minecraft.world.phys.Vec3 getClosestSnappingPosition(Level level, BlockPos pos,
            net.minecraft.world.phys.Vec3 itemPos) {

        BlockPos beltPos = pos;
        if (level.getBlockState(pos).getBlock() == this) {
            beltPos = pos.above();
        }
        Direction dir = travelDirection(level, beltPos);

        double clampedX = Math.max(beltPos.getX(), Math.min(beltPos.getX() + 1, itemPos.x));
        double clampedZ = Math.max(beltPos.getZ(), Math.min(beltPos.getZ() + 1, itemPos.z));

        double posX = beltPos.getX() + 0.5;
        double posZ = beltPos.getZ() + 0.5;

        if (dir.getStepX() != 0) posX = clampedX;
        if (dir.getStepZ() != 0) posZ = clampedZ;

        return new net.minecraft.world.phys.Vec3(posX, beltPos.getY() + 0.25D, posZ);
    }

    /** The travel direction is stored on the core - the dummy cells above do not carry their own. */
    private Direction travelDirection(Level level, BlockPos pos) {
        net.minecraft.world.level.block.state.BlockState own = level.getBlockState(pos);
        if (own.hasProperty(FACING)) return own.getValue(FACING).getClockWise();

        for (int down = 1; down <= 2; down++) {
            net.minecraft.world.level.block.state.BlockState below = level.getBlockState(pos.below(down));
            if (below.getBlock() == this && below.hasProperty(FACING)) return below.getValue(FACING).getClockWise();
        }
        return Direction.NORTH.getClockWise();
    }
    public static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16, 16);

    public MachineConveyorPressBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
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
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED; // Piston/belt is rendered by ConveyorPressRenderer (RenderConveyorPress)
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineConveyorPressBlockEntity(pos, state);
    }

    /** Fadenkreuz-HUD: Port von {@code MachineConveyorPress.printHook} (HE-Puffer + Stempel). */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MachineConveyorPressBlockEntity press)) return;

        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();
        text.add(net.minecraft.network.chat.Component.literal(
                shortNumber(press.getEnergyStored()) + "HE / " + shortNumber(press.getMaxEnergyStored()) + "HE"));

        ItemStack stamp = press.getStampStack();
        if (stamp.isEmpty()) {
            text.add(net.minecraft.network.chat.Component.literal("Installed stamp: NONE")
                    .withStyle(net.minecraft.ChatFormatting.RED));
        } else {
            text.add(net.minecraft.network.chat.Component.literal("Installed stamp: ")
                    .append(stamp.getHoverName()));
        }

        com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
    }

    /** Port of {@code BobMathUtil.getShortNumber} (as in original: k/M/G/T/P/E with two digits). */
    private static String shortNumber(long value) {
        double res;
        String suffix = "";
        long abs = Math.abs(value);
        if (abs >= 1_000_000_000_000_000_000L) { res = value / 1.0E18; suffix = "E"; }
        else if (abs >= 1_000_000_000_000_000L) { res = value / 1.0E15; suffix = "P"; }
        else if (abs >= 1_000_000_000_000L) { res = value / 1.0E12; suffix = "T"; }
        else if (abs >= 1_000_000_000L) { res = value / 1.0E9; suffix = "G"; }
        else if (abs >= 1_000_000L) { res = value / 1.0E6; suffix = "M"; }
        else if (abs >= 1_000L) { res = value / 1.0E3; suffix = "k"; }
        else { return Long.toString(value); }
        res = res <= -100.0 ? Math.round(res * 10.0) / 10.0 : Math.round(res * 100.0) / 100.0;
        return res + suffix;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (state.getBlock() != newState.getBlock()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MachineConveyorPressBlockEntity press) {
                press.dropInventoryContents();
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {

        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof MachineConveyorPressBlockEntity press)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);

        if (held.getItem() == ModItems.SCREWDRIVER.get()) {
            ItemStack removed = press.removeStamp();
            if (removed.isEmpty()) return InteractionResult.PASS;
            if (!player.getInventory().add(removed)) {
                player.drop(removed, false);
            }
            return InteractionResult.CONSUME;
        }

        if (press.tryInsertStamp(player, held)) {
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
        }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {

        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof MachineConveyorPressBlockEntity press)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);

        if (held.getItem() == ModItems.SCREWDRIVER.get()) {
            ItemStack removed = press.removeStamp();
            if (removed.isEmpty()) return InteractionResult.PASS;
            if (!player.getInventory().add(removed)) {
                player.drop(removed, false);
            }
            return InteractionResult.CONSUME;
        }

        if (press.tryInsertStamp(player, held)) {
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
        }
    *///?}


    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.CONVEYOR_PRESS_BE.get(), MachineConveyorPressBlockEntity::tick);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineConveyorPressBlock> CODEC = simpleCodec(MachineConveyorPressBlock::new);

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

    // Verbatim port of the original MachineConveyorPress.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {0, 0, 0, Direction.EAST.get3DDataValue()},
            {0, 0, 0, Direction.WEST.get3DDataValue()},
            {0, 0, 0, Direction.SOUTH.get3DDataValue()},
            {0, 0, 0, Direction.NORTH.get3DDataValue()},
            {0, 0, 0, Direction.DOWN.get3DDataValue()}
        }, facing);
    }
}

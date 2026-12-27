package com.hbm_m.block.machines;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.PWRBlockEntity;
import com.hbm_m.blockentity.machines.PWRControllerBlockEntity;
import com.hbm_m.item.ModItems;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * PWR reactor controller. 1:1 port of {@code com.hbm.blocks.machine.MachinePWRController}
 * (1.7.10): right-clicking an unassembled controller flood-fills the structure behind it
 * (opposite its facing direction) and replaces every matched part with the {@code pwr_block}
 * carrier ({@link PWRBlock} + {@link PWRBlockEntity}), setting {@link PWRBlock#PORT} for ports.
 * Right-clicking an assembled controller opens the GUI unless sneaking or holding the PWR Printer
 * (see {@code PWRFuelPrinterItem}).
 */
public class MachinePWRControllerBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private static final int MAX_ASSEMBLY_SIZE = 4096;

    public MachinePWRControllerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PWRControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PWR_CONTROLLER_BE.get(), PWRControllerBlockEntity::tick);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof PWRControllerBlockEntity controller)) {
            return InteractionResult.PASS;
        }

        if (!controller.assembled) {
            assemble(level, pos, state.getValue(FACING), player);
            return InteractionResult.SUCCESS;
        }

        if (player.getItemInHand(hand).getItem() == ModItems.PWR_PRINTER.get()) {
            return InteractionResult.PASS;
        }

        if (level.getBlockEntity(pos) instanceof MenuProvider menuProvider) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, menuProvider, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.SUCCESS;
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof PWRControllerBlockEntity controller)) {
            return InteractionResult.PASS;
        }

        if (!controller.assembled) {
            assemble(level, pos, state.getValue(FACING), player);
            return InteractionResult.SUCCESS;
        }

        if (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() == ModItems.PWR_PRINTER.get()
                || player.getItemInHand(InteractionHand.OFF_HAND).getItem() == ModItems.PWR_PRINTER.get()) {
            return InteractionResult.PASS;
        }

        if (level.getBlockEntity(pos) instanceof MenuProvider menuProvider) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, menuProvider, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.SUCCESS;
    }
    *///?}

    // ── Assembly (1:1 port of MachinePWRController.assemble/floodFill) ────────

    public void assemble(Level level, BlockPos controllerPos, Direction facing, @Nullable Player player) {
        Map<BlockPos, Block> assembly = new HashMap<>();
        Set<BlockPos> fuelRods = new HashSet<>();
        Set<BlockPos> sources = new HashSet<>();
        boolean[] errored = { false };
        boolean[] sizeErrored = { false };

        assembly.put(controllerPos, this);

        Direction dir = facing.getOpposite();
        floodFill(level, controllerPos.relative(dir), assembly, fuelRods, sources, errored, sizeErrored, player);

        if (fuelRods.isEmpty()) {
            sendError(level, controllerPos, "Fuel rods required", player);
            errored[0] = true;
        }
        if (sources.isEmpty()) {
            sendError(level, controllerPos, "Neutron sources required", player);
            errored[0] = true;
        }

        if (!(level.getBlockEntity(controllerPos) instanceof PWRControllerBlockEntity controller)) {
            return;
        }

        if (!errored[0]) {
            for (Map.Entry<BlockPos, Block> entry : assembly.entrySet()) {
                BlockPos partPos = entry.getKey();
                Block block = entry.getValue();

                if (block == ModBlocks.PWR_CONTROLLER.get() || partPos.equals(controllerPos)) {
                    continue;
                }

                BlockState carrier = ModBlocks.PWR_BLOCK.get().defaultBlockState()
                        .setValue(PWRBlock.PORT, block == ModBlocks.PWR_PORT.get());
                level.setBlock(partPos, carrier, 3);

                if (level.getBlockEntity(partPos) instanceof PWRBlockEntity pwr) {
                    pwr.setup(block, controllerPos);
                }
            }

            controller.setup(assembly, fuelRods);
        }

        controller.setAssembled(!errored[0]);
    }

    private void floodFill(Level level, BlockPos pos, Map<BlockPos, Block> assembly, Set<BlockPos> fuelRods,
                           Set<BlockPos> sources, boolean[] errored, boolean[] sizeErrored, @Nullable Player player) {
        if (assembly.containsKey(pos)) return;
        if (assembly.size() >= MAX_ASSEMBLY_SIZE) {
            errored[0] = true;
            if (!sizeErrored[0]) {
                sizeErrored[0] = true;
                sendError(level, pos, "Max size exceeded", player);
            }
            return;
        }

        Block block = level.getBlockState(pos).getBlock();

        if (block instanceof PWRPart part) {
            PWRPart.Kind kind = part.getKind();
            if (kind.isCasing()) {
                assembly.put(pos, block);
                return;
            }

            assembly.put(pos, block);
            if (kind == PWRPart.Kind.FUEL) fuelRods.add(pos);
            if (kind == PWRPart.Kind.NEUTRON_SOURCE) sources.add(pos);

            floodFill(level, pos.relative(Direction.EAST), assembly, fuelRods, sources, errored, sizeErrored, player);
            floodFill(level, pos.relative(Direction.WEST), assembly, fuelRods, sources, errored, sizeErrored, player);
            floodFill(level, pos.relative(Direction.UP), assembly, fuelRods, sources, errored, sizeErrored, player);
            floodFill(level, pos.relative(Direction.DOWN), assembly, fuelRods, sources, errored, sizeErrored, player);
            floodFill(level, pos.relative(Direction.SOUTH), assembly, fuelRods, sources, errored, sizeErrored, player);
            floodFill(level, pos.relative(Direction.NORTH), assembly, fuelRods, sources, errored, sizeErrored, player);
            return;
        }

        sendError(level, pos, "Non-reactor block", player);
        errored[0] = true;
    }

    /**
     * Substitutes for the original's in-world particle/label marker packet (that exact particle
     * type - a floating text billboard - has no equivalent in this port's particle system): a
     * chat message plus a highlight on the offending block, using the highlight system this port
     * already has (see {@code MultiblockStructureHelper}'s obstruction highlighting).
     */
    public static void sendError(Level level, BlockPos pos, String message, @Nullable Player player) {
        if (player == null) {
            return;
        }
        player.displayClientMessage(Component.literal(message
                + " (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")"), true);
        if (player instanceof ServerPlayer serverPlayer) {
            com.hbm_m.network.HighlightBlocksPacket.sendTo(serverPlayer, java.util.List.of(pos));
        }
    }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.BlockGetter level,
                                java.util.List<Component> list, net.minecraft.world.item.TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx,
                                java.util.List<Component> list, net.minecraft.world.item.TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachinePWRControllerBlock> CODEC = simpleCodec(MachinePWRControllerBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

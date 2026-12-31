package com.hbm_m.block.machines.pile;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.pile.PileBaseBlockEntity;
import com.hbm_m.blockentity.machines.pile.PileCoreBlockEntity;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Shared base for the three pile devices - loader, vent, and control rod drive.
 *
 * <p><b>Deviation from original:</b> there, all three are a single block
 * ({@code BlockPileDevice}) with twelve metadata values because 1.7.10 only had those - four directions times
 * three variants. This port turns them into three separate blocks with a facing direction, which accomplishes
 * the same on 1.20 and keeps the blockstate space clean.</p>
 *
 * <p>{@link HorizontalDirectionalBlock#FACING} always points <b>away from the pile</b>: the
 * associated channel block lies opposite the facing direction, and redstone is read
 * in front of it.</p>
 */
public abstract class PileDeviceBlock extends BaseEntityBlock implements com.hbm_m.interfaces.ILookOverlay {

    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            HorizontalDirectionalBlock.FACING;

    protected PileDeviceBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /**
     * Порт {@code BlockPileDevice.printHook}: у загрузчика — температура канала, вкладыш и задний
     * стержень с выгоранием; у привода — уровень извлечения. У вентиля строк нет — как и
     * в оригинале, HUD вовсе не выводится. Заголовок берётся из описания конкретного блока
     * (в оригинале — имя предмета по метадате).
     */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        BlockEntity tile = level.getBlockEntity(pos);

        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();

        if (tile instanceof com.hbm_m.blockentity.machines.pile.PileLoaderBlockEntity device) {
            text.add(net.minecraft.network.chat.Component.literal("Temp: "
                    + (int) Math.round(device.getChannelTemp()) + " / "
                    + com.hbm_m.blockentity.machines.pile.PileCoreBlockEntity.MAX_HEAT + "°C"));
            if (!device.getStack().isEmpty()) {
                text.add(net.minecraft.network.chat.Component.literal("Loading: ")
                        .append(device.getStack().getHoverName()));
            }
            if (!device.getChannelStack().isEmpty()) {
                text.add(net.minecraft.network.chat.Component.literal("Last rod: ")
                        .append(device.getChannelStack().getHoverName()));
                if (device.getChannelDepletion() > 0) {
                    text.add(net.minecraft.network.chat.Component.literal("Depletion: "
                            + (int) Math.round(device.getChannelDepletion()) + "%"));
                }
            }
        }

        if (tile instanceof com.hbm_m.blockentity.machines.pile.PileControlBlockEntity device) {
            text.add(net.minecraft.network.chat.Component.literal(
                    "Extraction level: " + (int) (device.getExtension() * 100) + "%"));
        }

        if (!text.isEmpty()) {
            com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                    net.minecraft.network.chat.Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
        }
    }

    /** Original {@code addInformation}: {@code addStandardInfo} (Umschalttaste zeigt {@code .desc}). */
    @Override
    //? if < 1.21.1 {
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.BlockGetter level, java.util.List<net.minecraft.network.chat.Component> list, net.minecraft.world.item.TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, java.util.List<net.minecraft.network.chat.Component> list, net.minecraft.world.item.TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        // Moving parts (rod, lever/slide, fan wheel) are drawn by PileDeviceRenderers (RenderPile*).
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /**
     * Original: {@code onBlockPlaced} uses the clicked face for loader and vent,
     * {@code onBlockPlacedBy} uses the player's facing for the control rod drive. Both
     * boil down to the same rule here because the drive is placed from above anyway.
     */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (face.getAxis() == Direction.Axis.Y) {
            face = context.getHorizontalDirection().getOpposite();
        }
        return defaultBlockState().setValue(FACING, face);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /**
     * 1:1 port of {@code BlockPileDevice.onScrew}: using the hand drill on a device acts on the
     * channel block behind it - so you don't have to clear the pile first to modify it.
     */
    protected InteractionResult passDrillThrough(BlockState state, Level level, BlockPos pos,
                                                 Player player, InteractionHand hand, boolean vertical) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() != ModItems.HAND_DRILL.get() && held.getItem() != ModItems.HAND_DRILL_DESH.get()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) return InteractionResult.SUCCESS;

        Direction facing = state.getValue(FACING);
        BlockPos target = vertical ? pos.below() : pos.relative(facing.getOpposite());
        // The drill hits the channel from outside, i.e., from the device's direction.
        Direction drillDir = vertical ? Direction.DOWN : facing.getOpposite();

        if (!level.getBlockState(target).is(ModBlocks.PILE_BLOCK.get())) return InteractionResult.CONSUME;

        BlockEntity tile = level.getBlockEntity(target);
        if (tile instanceof PileBaseBlockEntity pile) {
            PileCoreBlockEntity core = pile.getCore(level);
            if (core != null && core.drillChannel(level, target, drillDir, player)) com.hbm_m.item.tool.ItemTooling.onScrewed(player, hand);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, level, pos, newState, isMoving);
    }

    protected abstract InteractionResult interact(BlockState state, Level level, BlockPos pos,
                                                  Player player, InteractionHand hand, BlockHitResult hit);

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        return interact(state, level, pos, player, hand, hit);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        return interact(state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }
    *///?}
}

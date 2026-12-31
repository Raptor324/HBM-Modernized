package com.hbm_m.block.machines;

import com.hbm_m.platform.PlatformHooks;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.block.IToolable;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineFanBlockEntity;
import com.hbm_m.network.InfoToastPacket;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 1:1 {@code MachineFan}: redstone-powered fan, piston-like orientation, pushes entities up to ten
 * blocks away. Screwdriver reverses direction, hand drill toggles distance falloff, defuser pulls instead
 * of blowing.
 */
public class MachineFanBlock extends BaseEntityBlock implements IToolable {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    private static final VoxelShape SUPPORT_AXIS_Y = Block.box(0.0, 1.0, 0.0, 16.0, 15.0, 16.0);
    private static final VoxelShape SUPPORT_AXIS_Z = Block.box(0.0, 0.0, 1.0, 16.0, 16.0, 15.0);
    private static final VoxelShape SUPPORT_AXIS_X = Block.box(1.0, 0.0, 0.0, 15.0, 16.0, 16.0);

    public MachineFanBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Original {@code BlockPistonBase.determineOrientation}: faces the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, determineOrientation(ctx.getClickedPos(), ctx.getPlayer()));
    }

    public static Direction determineOrientation(BlockPos pos, @Nullable LivingEntity player) {
        if (player == null) return Direction.UP;
        if (Mth.abs((float) player.getX() - pos.getX()) < 2.0F && Mth.abs((float) player.getZ() - pos.getZ()) < 2.0F) {
            // 1.7.10: posY + 1.82 - yOffset == feetY + 1.82 (1.20.1 Player.getMyRidingOffset() is -0.35, not 0).
            double d0 = player.getY() + 1.82D;
            if (d0 - pos.getY() > 2.0D) return Direction.UP;
            if (pos.getY() - d0 > 0.0D) return Direction.DOWN;
        }
        int l = Mth.floor(player.getYRot() * 4.0F / 360.0F + 0.5D) & 3;
        return switch (l) {
            case 0 -> Direction.NORTH;
            case 1 -> Direction.EAST;
            case 2 -> Direction.SOUTH;
            default -> Direction.WEST;
        };
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /** 1:1 {@code MachineFan.isSideSolid}: only the 4 casing sides are solid, not the open intake/exhaust faces. */
    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return switch (state.getValue(FACING).getAxis()) {
            case Y -> SUPPORT_AXIS_Y;
            case Z -> SUPPORT_AXIS_Z;
            case X -> SUPPORT_AXIS_X;
        };
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineFanBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.FAN_BE.get(), MachineFanBlockEntity::tick);
    }

    @Override
    public boolean onScrew(Level world, Player player, BlockPos pos, Direction side, float fX, float fY, float fZ, InteractionHand hand, ToolType tool) {
        BlockState state = world.getBlockState(pos);

        if (tool == ToolType.SCREWDRIVER) {
            world.setBlock(pos, state.setValue(FACING, state.getValue(FACING).getOpposite()), 3);
            return true;
        }

        if (tool == ToolType.HAND_DRILL) {
            if (world.getBlockEntity(pos) instanceof MachineFanBlockEntity tile) {
                tile.falloff = !tile.falloff;
                tile.setChanged();
                inform(world, player, pos, tile.falloff ? ".falloffOn" : ".falloffOff");
            }
            return true;
        }

        if (tool == ToolType.DEFUSER) {
            if (world.getBlockEntity(pos) instanceof MachineFanBlockEntity tile) {
                tile.suck = !tile.suck;
                tile.setChanged();
                inform(world, player, pos, tile.suck ? ".suckOn" : ".suckOff");
            }
            return true;
        }

        return false;
    }

    private void inform(Level world, Player player, BlockPos pos, String suffix) {
        if (world.isClientSide) return;
        if (player instanceof ServerPlayer sp) {
            InfoToastPacket.sendTo(sp, Component.translatable(getDescriptionId() + suffix).withStyle(ChatFormatting.GOLD), 20, 10, 0xFFAA00);
        }
        world.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5F, 0.5F);
    }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> list, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> list, TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineFanBlock> CODEC = simpleCodec(MachineFanBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    *///?}
}

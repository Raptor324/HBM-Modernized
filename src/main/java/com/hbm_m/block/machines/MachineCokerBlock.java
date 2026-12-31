package com.hbm_m.block.machines;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineCokerBlockEntity;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 1:1 {@code MachineCoker}: 3x3 tower 23 blocks high ({@code {22,0,1,1,1,1}}, {@code getOffset 1}), topped from
 * height 1 by a 5x5 box six blocks high, four supports at the corners, and the four diagonal cells next to the core
 * as ports. The model is static (original {@code renderAll}) and provided as a block model.
 */
public class MachineCokerBlock extends DummyableMachineBlock {

    public MachineCokerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        return DummyableStructureBuilder.create()
                .box(22, 0, 1, 1, 1, 1)
                .boxAt(0, 1, 0, 5, 0, 2, 2, 2, 2)
                .boxAt(2, 1, 2, 0, 1, 0, 0, 0, 0)
                .boxAt(-2, 1, 2, 0, 1, 0, 0, 0, 0)
                .boxAt(2, 1, -2, 0, 1, 0, 0, 0, 0)
                .boxAt(-2, 1, -2, 0, 1, 0, 0, 0, 0)
                .extraFluidItem(1, 0, 1)
                .extraFluidItem(-1, 0, 1)
                .extraFluidItem(1, 0, -1)
                .extraFluidItem(-1, 0, -1)
                .placementOffset(1)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Nullable
    @Override
    public double[][] getAABBExtras() {
        return new double[][] {
            {0, 0, 0.5, -0.3, 0.4, -0.4, 1}
        };
    }

    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineCokerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.COKER_BE.get(),
                (lvl, pos, st, be) -> MachineCokerBlockEntity.tick(lvl, pos, st, (MachineCokerBlockEntity) be));
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide()); // Original standardOpenBehavior: returns true without GUI when sneaking
        return open(level, pos, player);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide()); // Original standardOpenBehavior: geschlichen true ohne GUI
        return open(level, pos, player);
    }
    *///?}

    private InteractionResult open(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MachineCokerBlockEntity coker) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, coker, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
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
    /*public static final com.mojang.serialization.MapCodec<MachineCokerBlock> CODEC = simpleCodec(MachineCokerBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() { return CODEC; }
    *///?}
    // Verbatim port of the original MachineCoker.getAllPorts.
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

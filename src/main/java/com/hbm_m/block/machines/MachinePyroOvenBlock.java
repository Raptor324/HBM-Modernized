package com.hbm_m.block.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachinePyroOvenBlockEntity;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 1:1 {@code MachinePyroOven}: {@code getDimensions {2,0,3,3,2,2}} (7 long, 5 wide, 3 high), {@code getOffset 3};
 * connection cells ({@code makeExtra}) are the five cells on the long side ({@code rot * 2}, {@code rot =
 * dir.getRotation(DOWN)}) and the chimney on top ({@code -rot}, two high). Rendered by {@code PyroOvenRenderer}.
 */
public class MachinePyroOvenBlock extends DummyableMachineBlock {

    public MachinePyroOvenBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        // extra(forward, up, side) computes with rot = dir.getRotation(UP); the original uses getRotation(DOWN) = -side.
        DummyableStructureBuilder b = DummyableStructureBuilder.create().box(2, 0, 3, 3, 2, 2);
        for (int i = -2; i <= 2; i++) b.extra(i, 0, -2);
        b.extra(0, 2, 1);
        return b.placementOffset(3).build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachinePyroOvenBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.PYROOVEN_BE.get(),
                (lvl, pos, st, be) -> MachinePyroOvenBlockEntity.tick(lvl, pos, st, (MachinePyroOvenBlockEntity) be));
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide()); // Original standardOpenBehavior: sneaking returns true without GUI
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
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MachinePyroOvenBlockEntity pyro) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, pyro, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachinePyroOvenBlock> CODEC = simpleCodec(MachinePyroOvenBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() { return CODEC; }
    *///?}

    // Verbatim port of the original MachinePyroOven.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {-2, 0, -2, Direction.WEST.get3DDataValue()},
            {-2, 0, -1, Direction.WEST.get3DDataValue()},
            {-2, 0, 0, Direction.WEST.get3DDataValue()},
            {-2, 0, 1, Direction.WEST.get3DDataValue()},
            {-2, 0, 2, Direction.WEST.get3DDataValue()},
            {1, 2, 0, Direction.UP.get3DDataValue()}
        }, facing);
    }
}

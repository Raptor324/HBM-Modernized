package com.hbm_m.block.machines;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity;

import dev.architectury.registry.menu.MenuRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 1:1 {@code LaunchpadSoyuz}: Rampe mit Versorgungsturm (51 hoch), zwei 58 Bloecke langen Schienen fuer den
 * Transportwagen und zwoelf Anschluessen an den Raendern, Offset 2. Alle Quader aus {@code getAllDimensions()} des
 * Originals; gezeichnet vom {@code LaunchpadSoyuzRenderer}.
 */
public class LaunchpadSoyuzBlock extends DummyableMachineBlock {

    public LaunchpadSoyuzBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected com.hbm_m.multiblock.MultiblockStructureHelper defineStructure() {
        com.hbm_m.multiblock.DummyableStructureBuilder b = com.hbm_m.multiblock.DummyableStructureBuilder.create()
                .box(2, 0, 2, 2, 2, 2)
                .box(3, 0, 2, 1, 1, 2)
                .box(2, -2, 2, 2, -2, 10)
                .box(2, -2, 10, -2, 2, 10)
                .box(3, -3, 9, 1, 1, 9)
                .box(1, 0, 2, 2, -6, 10)
                .box(1, 0, 10, -6, 2, 2)
                .box(1, 0, 10, -6, -6, 10)
                // Schienen
                .boxAt(2, 0, 0, 0, 0, 0, 0, -10, 58)
                .boxAt(2, 0, 0, 1, -1, 0, 0, -56, 58)
                .boxAt(-10, 0, 0, 0, 0, 0, 0, -10, 58)
                .boxAt(-10, 0, 0, 1, -1, 0, 0, -56, 58)
                // Versorgungsturm
                .box(2, 0, 2, 1, 7, -3)
                .boxAt(-7, 0, 0, 2, 0, 2, 1, 7, -3) // fillSpace setzt -7 (getAllDimensions nennt -6)
                .boxAt(-4, 2, 0, 0, 0, 1, 1, 7, -3)
                .boxAt(-4, 2, 0, 1, -1, 5, 5, 7, -3)
                .boxAt(-4, 2, 0, 3, -2, 4, 4, 7, -3)
                .boxAt(-4, 2, 0, 6, -4, 3, 3, 7, -3)
                .boxAt(-4, 2, 0, 51, -7, 2, 2, 7, -3)
                .boxAt(0, 0, 5, 7, 0, -2, 3, 2, 2);
        // Anschluesse (makeExtra)
        int[][] ports = { {2, 1}, {2, -1}, {2, -7}, {2, -9}, {-10, 1}, {-10, -1}, {-10, -7}, {-10, -9},
                {1, -10}, {-1, -10}, {-7, -10}, {-9, -10} };
        for (int[] p : ports) b.extra(p[0], 1, p[1]);
        return b.placementOffset(2)
                .build(() -> com.hbm_m.block.ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LaunchpadSoyuzBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.LAUNCHPAD_SOYUZ_BE.get(), LaunchpadSoyuzBlockEntity::tick);
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return open(level, pos, player);
    }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return open(level, pos, player);
    }
    *///?}

    private InteractionResult open(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide() && !player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof LaunchpadSoyuzBlockEntity pad) {
            MenuRegistry.openExtendedMenu((ServerPlayer) player, pad, buf -> buf.writeBlockPos(pos));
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
    /*public static final com.mojang.serialization.MapCodec<LaunchpadSoyuzBlock> CODEC = simpleCodec(LaunchpadSoyuzBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

package com.hbm_m.block.machines;

import com.hbm_m.api.fluids.IFluidConnectorBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.MachineDrainBlockEntity;
import com.hbm_m.interfaces.IItemFluidIdentifier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code MachineDrain} (1.7.10): the drain.
 *
 * <p>Like the original, it occupies three blocks in a row ({@code getDimensions {0,0,2,0,0,0}}) -
 * the core in front, two dummy cells behind it.</p>
 */
public class MachineDrainBlock extends com.hbm_m.block.machines.DummyableMachineBlock implements IFluidConnectorBlock, com.hbm_m.interfaces.ILookOverlay {

    public MachineDrainBlock(Properties properties) { super(properties); }

    @Override
    protected com.hbm_m.multiblock.MultiblockStructureHelper defineStructure() {
        return com.hbm_m.multiblock.DummyableStructureBuilder.create()
                .box(0, 0, 2, 0, 0, 0)
                .placementOffset(0)
                .build(() -> com.hbm_m.block.ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    /** Порт {@code MachineDrain.printHook}: зелёная подача и содержимое единственного бака. */
    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MachineDrainBlockEntity drain)) return;

        com.hbm_m.inventory.fluid.tank.FluidTank tank = drain.getTank();
        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();
        text.add(net.minecraft.network.chat.Component.literal("-> ").withStyle(net.minecraft.ChatFormatting.GREEN)
                .append(net.minecraft.network.chat.Component.literal("")
                        .append(com.hbm_m.inventory.fluid.FluidType.forFluid(tank.getTankType()).getLocalizedName())
                        .withStyle(net.minecraft.ChatFormatting.WHITE))
                .append(net.minecraft.network.chat.Component.literal(
                        ": " + tank.getFill() + "/" + tank.getMaxFill() + "mB")
                        .withStyle(net.minecraft.ChatFormatting.WHITE)));
        com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
    }

    @Nullable @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MachineDrainBlockEntity(pos, state);
    }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.MACHINE_DRAIN_BE.get(),
                (lvl, pos, st, be) -> MachineDrainBlockEntity.tick(lvl, pos, st, (MachineDrainBlockEntity) be));
    }

    //? if < 1.21.1 {
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {

        // Original MachineDrain.onBlockActivated: only when not sneaking on server, otherwise always consumed
        if (level.isClientSide() || player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide());

        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof IItemFluidIdentifier identifier)) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof MachineDrainBlockEntity be)) return InteractionResult.PASS;

        var fluid = identifier.getType(level, pos, held);
        be.retype(fluid);
        player.displayClientMessage(Component.literal("Changed type to ").withStyle(net.minecraft.ChatFormatting.YELLOW)
                .append(com.hbm_m.inventory.fluid.FluidType.forFluid(fluid).getLocalizedName()).append(Component.literal("!")), false);
        return InteractionResult.CONSUME;
        }
    //?} else {
    /*@Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {

        // Original MachineDrain.onBlockActivated: nur ohne Schleichen auf dem Server, sonst immer verbraucht
        if (level.isClientSide() || player.isShiftKeyDown()) return InteractionResult.sidedSuccess(level.isClientSide());

        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(held.getItem() instanceof IItemFluidIdentifier identifier)) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof MachineDrainBlockEntity be)) return InteractionResult.PASS;

        var fluid = identifier.getType(level, pos, held);
        be.retype(fluid);
        player.displayClientMessage(Component.literal("Changed type to ").withStyle(net.minecraft.ChatFormatting.YELLOW)
                .append(com.hbm_m.inventory.fluid.FluidType.forFluid(fluid).getLocalizedName()).append(Component.literal("!")), false);
        return InteractionResult.CONSUME;
        }
    *///?}


    @Override
    public boolean canConnect(net.minecraft.world.level.material.Fluid fluid, net.minecraft.world.level.LevelReader level, BlockPos pos, net.minecraft.core.Direction dir) {
        return dir != net.minecraft.core.Direction.UP && dir != net.minecraft.core.Direction.DOWN;
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineDrainBlock> CODEC = simpleCodec(MachineDrainBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }
    *///?}
}

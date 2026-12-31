package com.hbm_m.block.machines.fusion;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.blockentity.machines.fusion.FusionBoilerBlockEntity;
import com.hbm_m.multiblock.DummyableStructureBuilder;
import com.hbm_m.multiblock.MultiblockStructureHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1:1 port of {@code MachineFusionBoiler} (1.7.10) - turns plasma power into superheated steam.
 *
 * <p><b>Model orientation:</b> {@code boiler_fusion.obj} is built with its long axis along X
 * (X from -4.5 to 4.5, Z only from -2 to 2). The structure below is oriented the opposite way:
 * {@code getDimensions {3,0,4,4,1,1}} means N/S = 4+4+1 = 9 cells along Z and W/E = 1+1+1 = 3
 * cells along X. The model therefore lay sideways across its own hitbox and dummy cells. This is
 * fixed in {@code models/block/machines/boiler_fusion.json} via
 * {@code transform.rotation = [0, 90, 0]} - in the block model rather than here, because the
 * boiler has no BlockEntityRenderer that would need to rotate along with it.</p>
 */
public class MachineFusionBoilerBlock extends FusionMultiblockBlock implements com.hbm_m.interfaces.ILookOverlay {

    @Override
    public void printHook(com.hbm_m.interfaces.LookOverlaySink guiGraphics, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof FusionBoilerBlockEntity boiler)) return;

        java.util.List<net.minecraft.network.chat.Component> text = new java.util.ArrayList<>();
        text.add(net.minecraft.network.chat.Component.literal("-> ")
                .withStyle(net.minecraft.ChatFormatting.GREEN)
                .append(net.minecraft.network.chat.Component
                        .literal(com.hbm_m.util.EnergyFormatter.format(boiler.plasmaEnergySync) + " TU")
                        .withStyle(net.minecraft.ChatFormatting.WHITE)));

        com.hbm_m.inventory.fluid.tank.FluidTank[] tanks = boiler.getAllTanks();
        for (int i = 0; i < tanks.length; i++) {
            com.hbm_m.inventory.fluid.tank.FluidTank tank = tanks[i];
            text.add(net.minecraft.network.chat.Component.literal(i == 0 ? "-> " : "<- ")
                    .withStyle(i == 0 ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED)
                    .append(com.hbm_m.api.fluids.FluidLocalization.nameFromFluidId(
                            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(tank.getTankType()))
                            .copy().withStyle(net.minecraft.ChatFormatting.WHITE))
                    .append(net.minecraft.network.chat.Component
                            .literal(": " + tank.getFill() + "/" + tank.getMaxFill() + "mB")
                            .withStyle(net.minecraft.ChatFormatting.WHITE)));
        }

        com.hbm_m.interfaces.ILookOverlay.printGeneric(guiGraphics,
                net.minecraft.network.chat.Component.translatable(getDescriptionId()), 0xffff00, 0x404000, text);
    }


    public MachineFusionBoilerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MultiblockStructureHelper defineStructure() {
        // Original: MachineFusionBoiler - getDimensions {3,0,4,4,1,1}, vier Anschlusszellen, Offset 4
        return DummyableStructureBuilder.create()
                .box(3, 0, 4, 4, 1, 1)
                .extraFluidItem(-1, 0, 1, Direction.EAST)
                .extraFluidItem(-1, 0, -1, Direction.WEST)
                .extraFluidItem(2, 0, 1, Direction.EAST)
                .extraFluidItem(2, 0, -1, Direction.WEST)
                .build(() -> ModBlocks.UNIVERSAL_MACHINE_PART.get().defaultBlockState());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FusionBoilerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.FUSION_BOILER_BE.get(), FusionBoilerBlockEntity::tick);
    }

    //? if >1.20.1 {
    /*public static final com.mojang.serialization.MapCodec<MachineFusionBoilerBlock> CODEC = simpleCodec(MachineFusionBoilerBlock::new);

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
    // Verbatim port of the original MachineFusionBoiler.getAllPorts.
    @Override
    public int[][] getAllPorts(Direction facing) {
        return rotatePorts(new int[][] {
            {1, 0, -1, Direction.EAST.get3DDataValue()},
            {-1, 0, -1, Direction.WEST.get3DDataValue()},
            {1, 0, 2, Direction.EAST.get3DDataValue()},
            {-1, 0, 2, Direction.WEST.get3DDataValue()}
        }, facing);
    }

    // Verbatim port of the original MachineFusionBoiler.getAABBExtras.
    @Override
    public double[][] getAABBExtras() {
        return new double[][] {
            {1.5, 3.5, -4.5, -4.5, 1, -1}
        };
    }
}

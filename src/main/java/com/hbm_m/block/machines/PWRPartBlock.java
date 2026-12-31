package com.hbm_m.block.machines;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;

/**
 * 1:1 the PWR parts of the original: {@code BlockGenericTooltip} (heat exchanger, heat sink, neutron source,
 * reflector, casing, port) and {@code BlockPillarPWR} (fuel rod, control rod, coolant channel) - simple blocks with
 * tooltip. Upon assembly, the controller replaces them with the carrier {@code pwr_block}
 * ({@link PWRBlock}), which remembers the part.
 */
public class PWRPartBlock extends Block implements PWRPart {

    private final Kind kind;

    public PWRPartBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override public Kind getKind() { return kind; }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> list, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> list, TooltipFlag flag) {
    *///?}
        com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
    }

    /** 1:1 {@code BlockPillarPWR}. */
    public static class Pillar extends RotatedPillarBlock implements PWRPart {
        private final Kind kind;

        public Pillar(Kind kind, Properties properties) {
            super(properties);
            this.kind = kind;
        }

        @Override public Kind getKind() { return kind; }

        @Override
        //? if < 1.21.1 {
        public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> list, TooltipFlag flag) {
        //?} else {
        /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> list, TooltipFlag flag) {
        *///?}
            com.hbm_m.util.StandardInfo.add(list, getDescriptionId() + ".desc");
        }
    }
}

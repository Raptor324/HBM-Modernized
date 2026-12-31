package com.hbm_m.block.decorations;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RotatedPillarBlock;

/**
 * 1:1 {@code com.hbm.blocks.generic.BlockPipe}: purely decorative pipe, oriented by the clicked face
 * (meta 0 = Y, 4 = X, 8 = Z - matches {@link RotatedPillarBlock}). The four shapes (pipe, flange, frame,
 * quad pipe) are baked OBJ models from {@code RenderPipe}.
 */
public class DecoPipeBlock extends RotatedPillarBlock {

    public DecoPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    //? if < 1.21.1 {
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
    //?} else {
    /*public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext hbmTooltipCtx, List<Component> tooltip, TooltipFlag flag) {
    *///?}
        tooltip.add(Component.translatable("tooltip.hbm_m.deco_pipe"));
    }
}

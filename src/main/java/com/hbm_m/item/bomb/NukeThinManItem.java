package com.hbm_m.item.bomb;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.multiblock.MultiblockBlockItem;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public class NukeThinManItem extends MultiblockBlockItem {

    public NukeThinManItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHbmTooltip(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.hbm_m.nuke_thin_man").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}

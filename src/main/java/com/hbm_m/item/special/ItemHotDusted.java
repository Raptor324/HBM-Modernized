package com.hbm_m.item.special;

import java.util.List;

import javax.annotation.Nullable;

import com.hbm_m.item.ITooltipProvider;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code com.hbm.items.special.ItemHotDusted} ({@code ingot_steel_dusted}, meta 0-9 = fold count). The
 * metadata variants are separate items in the port ({@code steel_dusted_ingot}, {@code steel_dusted_ingot_1} ... {@code _9}).
 * The original's static {@code getMaxHeat} only shadows and is never called - the heat comes from ItemHot.
 */
public class ItemHotDusted extends ItemHot implements ITooltipProvider {

    public final int forged;

    public ItemHotDusted(int heat, int forged, ResourceLocation hotTexture, Properties properties) {
        super(heat, hotTexture, properties);
        this.forged = forged;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> list, TooltipFlag flag) {
        list.add(Component.translatable("item.hot_dusted.forged", forged));
    }
}

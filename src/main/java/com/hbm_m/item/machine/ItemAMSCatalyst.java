package com.hbm_m.item.machine;

import com.hbm_m.item.ITooltipProvider;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 port of {@code ItemCatalyst} (1.7.10): the catalysts of the Dark Fusion Core (AMS).
 *
 * <p><b>Two</b> of them go into the core, and together they determine what color the
 * reaction takes on - the core simply blends both color values. Without two catalysts,
 * the color stays zero, and without color the core will not even start.</p>
 *
 * <p>The four metrics work as follows: {@link #powerAbs} is a flat bonus to output,
 * {@link #powerMod} a multiplier on it, {@link #heatMod} controls heat generation, and
 * {@link #fuelMod} fuel consumption. They are balanced against each other - wanting more power
 * costs heat or fuel.</p>
 *
 * <p><b>Note:</b> in the original, the core reads {@code getColor()}, while the other three
 * metrics are never read anywhere - {@code getPowerAbs} and its siblings have not a single
 * caller there. This port keeps them anyway so they are ready for fine-tuning.</p>
 */
public class ItemAMSCatalyst extends Item implements ITooltipProvider {

    private final int color;
    private final long powerAbs;
    private final float powerMod;
    private final float heatMod;
    private final float fuelMod;

    public ItemAMSCatalyst(Properties properties, int color) {
        this(properties, color, 0L, 1.0F, 1.0F, 1.0F);
    }

    public ItemAMSCatalyst(Properties properties, int color, long powerAbs,
                           float powerMod, float heatMod, float fuelMod) {
        super(properties.stacksTo(1));
        this.color = color;
        this.powerAbs = powerAbs;
        this.powerMod = powerMod;
        this.heatMod = heatMod;
        this.fuelMod = fuelMod;
    }

    public int getColor() { return color; }

    // ── Static queries, as in the original ──────────────────────────────────

    public static long getPowerAbs(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemAMSCatalyst c ? c.powerAbs : 0L;
    }

    public static float getPowerMod(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemAMSCatalyst c ? c.powerMod : 0F;
    }

    public static float getHeatMod(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemAMSCatalyst c ? c.heatMod : 0F;
    }

    public static float getFuelMod(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemAMSCatalyst c ? c.fuelMod : 0F;
    }

    /** The color of a catalyst, or 0 if it is not one. */
    public static int colorOf(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemAMSCatalyst c ? c.color : 0;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hbm_m.ams_catalyst.spice").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hbm_m.ams_catalyst.colors").withStyle(ChatFormatting.GRAY));
    }
}

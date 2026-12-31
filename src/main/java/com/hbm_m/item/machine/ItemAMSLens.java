package com.hbm_m.item.machine;

import com.hbm_m.platform.StackNbt;

import com.hbm_m.item.ITooltipProvider;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 port of {@code ItemLens} (1.7.10): the field stabilizer lens.
 *
 * <p>It is the wear part of the Dark Fusion Core (AMS). Each tick the stabilizer
 * operates costs it as many points as the watts it is currently running - turning up the field
 * consumes lenses quadratically faster than one might think. Once depleted, it disappears
 * and the field collapses.</p>
 *
 * <p>Original: {@code 60 * 60 * 60 * 20 * 100} points - at one watt exactly one hundred hours, at
 * one hundred watts only one.</p>
 */
public class ItemAMSLens extends Item implements ITooltipProvider {

    /** Original: {@code new ItemLens(60 * 60 * 60 * 20 * 100)}. */
    public static final long DEFAULT_MAX_DAMAGE = 60L * 60L * 60L * 20L * 100L;

    private static final String KEY_DAMAGE = "damage";

    private final long maxDamage;

    public ItemAMSLens(Properties properties, long maxDamage) {
        super(properties.stacksTo(1));
        this.maxDamage = maxDamage;
    }

    /** Intentionally not named getMaxDamage - that is final in Item and refers to tool durability. */
    public long getLensCapacity() {
        return maxDamage;
    }

    public static long getLensDamage(ItemStack stack) {
        CompoundTag tag = StackNbt.read(stack);
        return tag == null ? 0L : tag.getLong(KEY_DAMAGE);
    }

    public static void setLensDamage(ItemStack stack, long damage) {
        StackNbt.orCreate(stack).putLong(KEY_DAMAGE, damage);
    }

    /** The load limit of this stack, or 0 if it is not a lens at all. */
    public static long maxDamageOf(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemAMSLens lens ? lens.maxDamage : 0L;
    }

    /** Whether the lens is still usable - the stabilizer checks this before each shot. */
    public static boolean isUsable(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        long max = maxDamageOf(stack);
        return max > 0 && getLensDamage(stack) < max;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getLensDamage(stack) > 0L;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        double left = 1D - (double) getLensDamage(stack) / (double) maxDamage;
        return (int) Math.round(13D * Math.max(0D, Math.min(1D, left)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x66CCFF;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        long left = Math.max(0L, maxDamage - getLensDamage(stack));
        int percent = (int) (left * 100L / maxDamage);

        tooltip.add(Component.translatable("tooltip.hbm_m.ams_lens.durability", left, maxDamage, percent)
                .withStyle(ChatFormatting.GRAY));
    }
}

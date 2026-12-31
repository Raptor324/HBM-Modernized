package com.hbm_m.item.fekal_electric;

import com.hbm_m.api.item.IBatteryItem;
import com.hbm_m.item.ITooltipProvider;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code com.hbm.items.machine.ItemBatteryCreative}: always at {@code Long.MAX_VALUE / 2} HE so it
 * serves as both an infinite source and an infinite sink, with transfer rate {@code Long.MAX_VALUE / 100}
 * to avoid {@code long} overflow in {@code PowerNet}.
 */
public class ItemCreativeBattery extends ModBatteryItem implements IBatteryItem, ITooltipProvider {

    private static final long TRANSFER_RATE = Long.MAX_VALUE / 100L;

    public ItemCreativeBattery(Properties pProperties) {
        super(pProperties.rarity(Rarity.EPIC).stacksTo(1), Long.MAX_VALUE, TRANSFER_RATE, TRANSFER_RATE);
    }

    @Override public void chargeBattery(ItemStack stack, long i) { }
    @Override public void setCharge(ItemStack stack, long i) { }
    @Override public void dischargeBattery(ItemStack stack, long i) { }
    @Override public long getCharge(ItemStack stack) { return Long.MAX_VALUE / 2L; }
    @Override public long getMaxCharge(ItemStack stack) { return Long.MAX_VALUE; }
    @Override public long getChargeRate(ItemStack stack) { return TRANSFER_RATE; }
    @Override public long getDischargeRate(ItemStack stack) { return TRANSFER_RATE; }

    @Override
    public void appendHbmTooltip(@NotNull ItemStack pStack, @Nullable Level pLevel, @NotNull List<Component> pTooltipComponents, @NotNull TooltipFlag pIsAdvanced) {
        pTooltipComponents.add(Component.translatable("tooltip.hbm_m.creative_battery_desc")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        pTooltipComponents.add(Component.translatable("tooltip.hbm_m.creative_battery_flavor")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
    }

    @Override
    public boolean isBarVisible(@NotNull ItemStack pStack) {
        return false;
    }

    @Override
    public int getBarWidth(@NotNull ItemStack pStack) {
        return 13; // Всегда полная
    }

    @Override
    public int getBarColor(@NotNull ItemStack pStack) {
        return 0xFF00FF; // Фиолетовый для креатива
    }
}
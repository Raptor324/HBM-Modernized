package com.hbm_m.item.tool;

import com.hbm_m.platform.StackNbt;

import java.util.List;

import javax.annotation.Nullable;

import com.hbm_m.api.item.IBatteryItem;
import com.hbm_m.util.BobMathUtil;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code com.hbm.items.tool.ItemToolAbilityPower}: ability tool with battery. Wear discharges
 * ({@code setDamage}); without charge ({@code charge < consumption}) it does not work.
 */
public class ItemToolAbilityPower extends ItemToolAbility implements IBatteryItem {

    public long maxPower = 1;
    public long chargeRate;
    public long consumption;

    public ItemToolAbilityPower(float damage, double movement, Tier material, EnumToolType type, long maxPower, long chargeRate, long consumption) {
        // Original setMaxDamage(1) with "damage > max" as break condition; 1.20 breaks at "damage >= max", hence 2
        super(damage, movement, material, type, new Properties().durability(2), true);
        this.maxPower = maxPower;
        this.chargeRate = chargeRate;
        this.consumption = consumption;
    }

    @Override
    public void chargeBattery(ItemStack stack, long i) {
        if (stack.getItem() instanceof ItemToolAbilityPower) {
            if (StackNbt.has(stack)) {
                StackNbt.tag(stack).putLong("charge", StackNbt.read(stack).getLong("charge") + i);
            } else {
                StackNbt.orCreate(stack).putLong("charge", i);
            }
        }
    }

    @Override
    public void setCharge(ItemStack stack, long i) {
        if (stack.getItem() instanceof ItemToolAbilityPower) {
            StackNbt.orCreate(stack).putLong("charge", i);
        }
    }

    @Override
    public void dischargeBattery(ItemStack stack, long i) {
        if (stack.getItem() instanceof ItemToolAbilityPower) {
            if (StackNbt.has(stack)) {
                StackNbt.tag(stack).putLong("charge", StackNbt.read(stack).getLong("charge") - i);
            } else {
                StackNbt.orCreate(stack).putLong("charge", this.maxPower - i);
            }

            if (StackNbt.read(stack).getLong("charge") < 0)
                StackNbt.tag(stack).putLong("charge", 0);
        }
    }

    @Override
    public long getCharge(ItemStack stack) {
        if (stack.getItem() instanceof ItemToolAbilityPower) {
            if (StackNbt.has(stack)) {
                return StackNbt.read(stack).getLong("charge");
            } else {
                CompoundTag t = StackNbt.orCreate(stack);
                t.putLong("charge", ((ItemToolAbilityPower) stack.getItem()).maxPower);
                return t.getLong("charge");
            }
        }

        return 0;
    }

    @Override
    public void appendHbmTooltip(ItemStack stack, @Nullable Level level, List<Component> list, TooltipFlag flag) {
        list.add(Component.literal("Charge: " + BobMathUtil.getShortNumber(getCharge(stack)) + " / " + BobMathUtil.getShortNumber(maxPower)));
        super.appendHbmTooltip(stack, level, list, flag);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getCharge(stack) < maxPower;
    }

    public double getDurabilityForDisplay(ItemStack stack) {
        return 1 - (double) getCharge(stack) / (double) maxPower;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return (int) Math.round(13.0D - getDurabilityForDisplay(stack) * 13.0D);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        float f = Math.max(0.0F, (float) (1.0D - getDurabilityForDisplay(stack)));
        return Mth.hsvToRgb(f / 3.0F, 1.0F, 1.0F);
    }

    @Override
    public boolean canOperate(ItemStack stack) {
        return getCharge(stack) >= this.consumption;
    }

    @Override
    public long getMaxCharge(ItemStack stack) {
        return maxPower;
    }

    @Override
    public long getChargeRate(ItemStack stack) {
        return chargeRate;
    }

    @Override
    public long getDischargeRate(ItemStack stack) {
        return 0;
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        // 1.20: ItemStack.setTag calls setDamageValue(0) - this must do nothing (otherwise infinite loop).
        if (damage <= 0) return;
        this.dischargeBattery(stack, damage * consumption);
    }

    // neo-pendant: ModCapabilities.registerBatteryItemCaps (RegisterCapabilitiesEvent, Item-Capabilities)
    //? if forge {
    @Override
    public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new com.hbm_m.api.energy.EnergyCapabilityProvider(stack, maxPower, chargeRate, 0);
    }
    //?}
}

package com.hbm_m.item.fekal_electric;

import com.hbm_m.item.ITooltipProvider;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.energy.EnergyCapabilityProvider;
import com.hbm_m.api.energy.ItemEnergyAccess;
import com.hbm_m.platform.PlatformHooks;
import com.hbm_m.util.BobMathUtil;
import com.hbm_m.util.TooltipUtil;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import com.hbm_m.platform.StackNbt;

//? if forge {
import net.minecraftforge.common.capabilities.ICapabilityProvider;
//?}

public class ModBatteryItem extends Item implements ITooltipProvider {
    protected final long capacity;
    protected final long maxReceive;
    protected final long maxExtract;

    public ModBatteryItem(Properties properties, long capacity, long maxReceive, long maxExtract) {
        super(properties.stacksTo(1));
        this.capacity = capacity;
        this.maxReceive = maxReceive;
        this.maxExtract = maxExtract;
    }

    public ModBatteryItem(Properties properties, long capacity, long maxExtract) {
        this(properties, capacity, maxExtract, maxExtract);
    }

    // --- Геттеры для параметров батареи ---
    public long getCapacity() {
        return capacity;
    }

    public long getMaxReceive() {
        return maxReceive;
    }

    public long getMaxExtract() {
        return maxExtract;
    }

    // neo-pendant: ModCapabilities.registerBatteryItemCaps (RegisterCapabilitiesEvent, Item-Capabilities)
    //? if forge {
    @Nullable
    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {

        return new EnergyCapabilityProvider(stack, this.capacity, this.maxReceive, this.maxExtract);
    }
    //?}

    // --- Статический метод для установки энергии ---
    /**
     * Устанавливает энергию в ItemStack батареи напрямую через NBT.
     * Используется для создания предзаряженных батарей в креатив табе.
     *
     * @param stack ItemStack батареи
     * @param energy Количество энергии для установки
     */
    public static void setEnergy(ItemStack stack, long energy) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ModBatteryItem battery)) {
            return;
        }

        long clampedEnergy = Math.max(0, Math.min(energy, battery.getCapacity()));
        StackNbt.edit(stack, t -> t.putLong("energy", clampedEnergy));
    }

    /**
     * 1:1 1.7.10 {@code ItemBattery}: standard batteries without an explicit energy tag start full
     * (critical for non-rechargeable batteries such as potato/PotatOS). {@code ItemBatteryPack} overrides to false.
     */
    public boolean startsFullWhenUncrafted() {
        return true;
    }

    /**
     * Получает текущий заряд батареи из NBT.
     *
     * @param stack ItemStack батареи
     * @return Количество энергии
     */
    public static long getEnergy(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.getItem() instanceof com.hbm_m.api.item.IBatteryItem ibat) {
            return ibat.getCharge(stack);
        }
        CompoundTag tag = StackNbt.read(stack);
        if (tag == null || !tag.contains("energy")) {
            if (stack.getItem() instanceof ModBatteryItem bat && bat.startsFullWhenUncrafted()) {
                return bat.getCapacity();
            }
            return 0;
        }
        return tag.getLong("energy");
    }

    @Override
    public boolean isBarVisible(@NotNull ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(@NotNull ItemStack stack) {
        var provider = ItemEnergyAccess.getHbmProvider(stack);
        if (provider.isPresent()) {
            var energy = provider.get();
            if (energy.getMaxEnergyStored() <= 0) return 0;
            return (int) Math.round(13.0 * energy.getEnergyStored() / (double) energy.getMaxEnergyStored());
        }

        return ItemEnergyAccess.getHbmReceiver(stack)
                .map(energy -> {
                    if (energy.getMaxEnergyStored() <= 0) return 0;
                    return (int) Math.round(13.0 * energy.getEnergyStored() / (double) energy.getMaxEnergyStored());
                })
                .orElse(0);
    }

    @Override
    public int getBarColor(@NotNull ItemStack stack) {
        float ratio = ItemEnergyAccess.getHbmProvider(stack)
                .map(energy -> {
                    if (energy.getMaxEnergyStored() <= 0) return 0.0f;
                    return (float) energy.getEnergyStored() / energy.getMaxEnergyStored();
                })
                .orElseGet(() -> ItemEnergyAccess.getHbmReceiver(stack)
                        .map(energy -> {
                            if (energy.getMaxEnergyStored() <= 0) return 0.0f;
                            return (float) energy.getEnergyStored() / energy.getMaxEnergyStored();
                        })
                        .orElse(0.0f));

        return Mth.hsvToRgb(ratio / 3.0F, 1.0F, 1.0F);
    }

    @Override
    public void appendHbmTooltip(@NotNull ItemStack stack, @Nullable Level level, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        // 1:1 Original ItemBattery.addInformation: drei Zeilen ohne Farbcode (grau), immer alle drei
        long charge = ItemEnergyAccess.getHbmProvider(stack).map(e -> e.getEnergyStored())
                .orElseGet(() -> ItemEnergyAccess.getHbmReceiver(stack).map(e -> e.getEnergyStored()).orElse(getEnergy(stack)));

        tooltip.add(TooltipUtil.gray("Energy stored: " + BobMathUtil.getShortNumber(charge) + "/" + BobMathUtil.getShortNumber(capacity) + "HE"));
        tooltip.add(TooltipUtil.gray("Charge rate: " + BobMathUtil.getShortNumber(maxReceive) + "HE/t"));
        tooltip.add(TooltipUtil.gray("Discharge rate: " + BobMathUtil.getShortNumber(maxExtract) + "HE/t"));
    }
}
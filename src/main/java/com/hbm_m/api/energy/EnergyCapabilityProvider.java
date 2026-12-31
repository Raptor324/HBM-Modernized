package com.hbm_m.api.energy;

import com.hbm_m.capability.ModCapabilities;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;
import com.hbm_m.platform.PlatformHooks;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import com.hbm_m.platform.StackNbt;
//? if forge {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
//?}

/**
 * Провайдер capability для ItemStack (батарейки).
 * Предоставляет IEnergyProvider и IEnergyReceiver для предметов.
 * Совместим с Forge Energy через LongEnergyWrapper.
 */

// neo-pendant: ModCapabilities.registerBatteryItemCaps (RegisterCapabilitiesEvent, Item-Capabilities)
//? if forge {
public class EnergyCapabilityProvider implements ICapabilityProvider {
    private final LazyOptional<ItemEnergyStorage> storage;

    public EnergyCapabilityProvider(ItemStack stack, long capacity, long maxReceive, long maxExtract) {
        this.storage = LazyOptional.of(() -> new ItemEnergyStorage(stack, capacity, maxReceive, maxExtract));
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ModCapabilities.HBM_ENERGY_PROVIDER && storage.resolve().map(s -> s.getProvideSpeed() > 0).orElse(false)) {
            return storage.cast();
        }
        if (cap == ModCapabilities.HBM_ENERGY_RECEIVER && storage.resolve().map(s -> s.getReceiveSpeed() > 0).orElse(false)) {
            return storage.cast();
        }
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY) {
            return storage.lazyMap(s -> new LongEnergyWrapper(s)).cast();
        }

        return LazyOptional.empty();
    }
//?}

//? if !forge {
/*public class EnergyCapabilityProvider {
*///?}

    public static class ItemEnergyStorage implements IEnergyProvider, IEnergyReceiver {
        private final ItemStack stack;
        private final long fallbackCapacity;
        private final long maxReceive;
        private final long maxExtract;

        public ItemEnergyStorage(ItemStack stack, long capacity, long maxReceive, long maxExtract) {
            this.stack = stack;
            this.fallbackCapacity = capacity;
            this.maxReceive = maxReceive;
            this.maxExtract = maxExtract;
        }

        private boolean isPoweredArmor() {
            return stack.getItem() instanceof com.hbm_m.api.item.IBatteryItem;
        }

        private com.hbm_m.api.item.IBatteryItem poweredArmor() {
            return (com.hbm_m.api.item.IBatteryItem) stack.getItem();
        }

        @Override
        public long getEnergyStored() {
            if (isPoweredArmor()) {
                return poweredArmor().getCharge(stack);
            }
            if (stack.getItem() instanceof com.hbm_m.item.fekal_electric.ModBatteryItem) {
                return com.hbm_m.item.fekal_electric.ModBatteryItem.getEnergy(stack);
            }
            return StackNbt.getLong(stack, "energy");
        }

        @Override
        public void setEnergyStored(long energy) {
            long max = getMaxEnergyStored();
            long clamped = Math.max(0, Math.min(energy, max));
            if (isPoweredArmor()) {
                poweredArmor().setCharge(stack, clamped);
            } else {
                StackNbt.putLong(stack, "energy", clamped);
            }
        }

        @Override
        public long getMaxEnergyStored() {
            if (isPoweredArmor()) {
                return poweredArmor().getMaxCharge(stack);
            }
            return this.fallbackCapacity;
        }

        @Override
        public long receiveEnergy(long maxReceive, boolean simulate) {
            if (!canReceive()) return 0;

            long energyStored = getEnergyStored();
            long energyReceived = Math.min(getMaxEnergyStored() - energyStored, Math.min(this.maxReceive, maxReceive));

            if (!simulate && energyReceived > 0) {
                setEnergyStored(energyStored + energyReceived);
            }

            return energyReceived;
        }

        @Override
        public long getReceiveSpeed() {
            return this.maxReceive;
        }

        @Override
        public Priority getPriority() {
            return Priority.NORMAL;
        }

        @Override
        public boolean canReceive() {
            return this.maxReceive > 0 && getEnergyStored() < getMaxEnergyStored();
        }

        @Override
        public long extractEnergy(long maxExtract, boolean simulate) {
            if (!canExtract()) return 0;

            long energyStored = getEnergyStored();
            long energyExtracted = Math.min(energyStored, Math.min(this.maxExtract, maxExtract));

            if (!simulate && energyExtracted > 0) {
                setEnergyStored(energyStored - energyExtracted);
            }

            return energyExtracted;
        }

        @Override
        public long getProvideSpeed() {
            return this.maxExtract;
        }

        @Override
        public boolean canExtract() {
            return this.maxExtract > 0 && getEnergyStored() > 0;
        }

        @Override
        public boolean canConnectEnergy(Direction side) {
            return true;
        }
    }
}
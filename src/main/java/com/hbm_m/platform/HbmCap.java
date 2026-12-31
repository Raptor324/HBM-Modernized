package com.hbm_m.platform;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.capability.ModCapabilities;
import com.hbm_m.interfaces.IEnergyConnector;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;

/**
 * Cross-loader capability key (Forge 1.20.1 + NeoForge 1.21.1/26.3).
 *
 * <p>Allows block entities to implement {@link HbmCapabilityProvider#getHbmCapability} once
 * without {@code //? if forge} / {@code //? elif neoforge} branching.</p>
 */
public final class HbmCap<T> {

    //? if forge {
    public static final HbmCap<net.minecraftforge.items.IItemHandler> ITEM_HANDLER =
            new HbmCap<>("item_handler", net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER);
    public static final HbmCap<net.minecraftforge.fluids.capability.IFluidHandler> FLUID_HANDLER =
            new HbmCap<>("fluid_handler", net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER);
    public static final HbmCap<net.minecraftforge.fluids.capability.IFluidHandlerItem> FLUID_HANDLER_ITEM =
            new HbmCap<>("fluid_handler_item", net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER_ITEM);
    public static final HbmCap<net.minecraftforge.energy.IEnergyStorage> ENERGY =
            new HbmCap<>("energy", net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY);
    public static final HbmCap<IEnergyProvider> HBM_ENERGY_PROVIDER =
            new HbmCap<>("hbm_energy_provider", ModCapabilities.HBM_ENERGY_PROVIDER);
    public static final HbmCap<IEnergyReceiver> HBM_ENERGY_RECEIVER =
            new HbmCap<>("hbm_energy_receiver", ModCapabilities.HBM_ENERGY_RECEIVER);
    public static final HbmCap<IEnergyConnector> HBM_ENERGY_CONNECTOR =
            new HbmCap<>("hbm_energy_connector", ModCapabilities.HBM_ENERGY_CONNECTOR);

    private final String name;
    /** Underlying Forge capability token. */
    public final net.minecraftforge.common.capabilities.Capability<T> forge;

    private HbmCap(String name, net.minecraftforge.common.capabilities.Capability<T> forge) {
        this.name = name;
        this.forge = forge;
    }

    /** Maps a Forge {@code Capability<T>} to its cross-loader {@code HbmCap<T>}, or {@code null} for foreign caps. */
    @SuppressWarnings("unchecked")
    public static <T> @Nullable HbmCap<T> fromForge(@Nullable net.minecraftforge.common.capabilities.Capability<T> cap) {
        if (cap == null) return null;
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER) return (HbmCap<T>) ITEM_HANDLER;
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER) return (HbmCap<T>) FLUID_HANDLER;
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY) return (HbmCap<T>) ENERGY;
        if (cap == ModCapabilities.HBM_ENERGY_PROVIDER) return (HbmCap<T>) HBM_ENERGY_PROVIDER;
        if (cap == ModCapabilities.HBM_ENERGY_RECEIVER) return (HbmCap<T>) HBM_ENERGY_RECEIVER;
        if (cap == ModCapabilities.HBM_ENERGY_CONNECTOR) return (HbmCap<T>) HBM_ENERGY_CONNECTOR;
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER_ITEM) return (HbmCap<T>) FLUID_HANDLER_ITEM;
        return null;
    }
    //?} elif neoforge {
    /*public static final HbmCap<net.minecraftforge.items.IItemHandler> ITEM_HANDLER =
            new HbmCap<>("item_handler", net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM);
    public static final HbmCap<net.minecraftforge.fluids.capability.IFluidHandler> FLUID_HANDLER =
            new HbmCap<>("fluid_handler", net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, null);
    public static final HbmCap<net.minecraftforge.fluids.capability.IFluidHandlerItem> FLUID_HANDLER_ITEM =
            new HbmCap<>("fluid_handler_item", null, net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
    public static final HbmCap<net.minecraftforge.energy.IEnergyStorage> ENERGY =
            new HbmCap<>("energy", net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.ITEM);
    public static final HbmCap<IEnergyProvider> HBM_ENERGY_PROVIDER =
            new HbmCap<>("hbm_energy_provider", ModCapabilities.HBM_ENERGY_PROVIDER, ModCapabilities.HBM_ITEM_ENERGY_PROVIDER);
    public static final HbmCap<IEnergyReceiver> HBM_ENERGY_RECEIVER =
            new HbmCap<>("hbm_energy_receiver", ModCapabilities.HBM_ENERGY_RECEIVER, ModCapabilities.HBM_ITEM_ENERGY_RECEIVER);
    public static final HbmCap<IEnergyConnector> HBM_ENERGY_CONNECTOR =
            new HbmCap<>("hbm_energy_connector", ModCapabilities.HBM_ENERGY_CONNECTOR, null);

    private final String name;
    /^* NeoForge block capability (null = item-only). ^/
    public final @Nullable net.neoforged.neoforge.capabilities.BlockCapability<T, net.minecraft.core.Direction> block;
    /^* NeoForge item capability (null = block-only). ^/
    public final @Nullable net.neoforged.neoforge.capabilities.ItemCapability<T, Void> item;

    private HbmCap(String name,
                   @Nullable net.neoforged.neoforge.capabilities.BlockCapability<T, net.minecraft.core.Direction> block,
                   @Nullable net.neoforged.neoforge.capabilities.ItemCapability<T, Void> item) {
        this.name = name;
        this.block = block;
        this.item = item;
    }
    *///?}

    /** Forge {@code Capability.orEmpty(other, opt)}. */
    public <R> LazyCap<R> orEmpty(HbmCap<R> other, LazyCap<T> opt) {
        return this == other ? opt.cast() : LazyCap.empty();
    }

    @Override
    public String toString() {
        return "HbmCap[" + name + "]";
    }
}

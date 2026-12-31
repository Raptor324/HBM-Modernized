package com.hbm_m.platform.legacy;

import com.hbm_m.lib.RefStrings;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;

/**
 * [NeoForge 26.x] Replacement for {@code Capabilities.ItemHandler/FluidHandler/EnergyStorage}.
 *
 * <p>NeoForge 26 removed the legacy handler capabilities in favor of the Transfer API
 * ({@code ResourceHandler}, {@code EnergyHandler}). Internally, the mod continues to use the
 * legacy interfaces from {@code com.hbm_m.platform.legacy}; for 26.x, Stonecutter redirects
 * {@code Capabilities.ItemHandler.BLOCK} etc. to the constants here
 * (see {@code mc26_legacy_caps} in stonecutter.gradle.kts).
 *
 * <p>The bridge to the Transfer API (hoppers, chests, third-party mods) is provided by {@code transfer.TransferBridge}.
 */
public final class LegacyCaps {

    private LegacyCaps() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "legacy_" + path);
    }

    public static final BlockCapability<IItemHandler, Direction> ITEM_HANDLER_BLOCK =
            BlockCapability.createSided(id("item_handler"), IItemHandler.class);
    public static final ItemCapability<IItemHandler, Void> ITEM_HANDLER_ITEM =
            ItemCapability.createVoid(id("item_handler"), IItemHandler.class);
    public static final EntityCapability<IItemHandler, Void> ITEM_HANDLER_ENTITY =
            EntityCapability.createVoid(id("item_handler"), IItemHandler.class);

    public static final BlockCapability<IFluidHandler, Direction> FLUID_HANDLER_BLOCK =
            BlockCapability.createSided(id("fluid_handler"), IFluidHandler.class);
    public static final ItemCapability<IFluidHandlerItem, Void> FLUID_HANDLER_ITEM =
            ItemCapability.createVoid(id("fluid_handler"), IFluidHandlerItem.class);

    public static final BlockCapability<IEnergyStorage, Direction> ENERGY_BLOCK =
            BlockCapability.createSided(id("energy"), IEnergyStorage.class);
    public static final ItemCapability<IEnergyStorage, Void> ENERGY_ITEM =
            ItemCapability.createVoid(id("energy"), IEnergyStorage.class);
}

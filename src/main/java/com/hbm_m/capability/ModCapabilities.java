package com.hbm_m.capability;

import com.hbm_m.interfaces.IEnergyConnector;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;
import net.minecraft.world.level.block.entity.BlockEntity;

//? if neoforge {
/*import net.neoforged.neoforge.capabilities.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import com.hbm_m.lib.RefStrings;
*///?}
import net.minecraftforge.eventbus.api.SubscribeEvent;
//? if forge {
import net.minecraftforge.common.capabilities.*;
//?}

//? if forge {
public class ModCapabilities {
    public static final Capability<IEnergyProvider>  HBM_ENERGY_PROVIDER  = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<IEnergyReceiver>  HBM_ENERGY_RECEIVER  = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<IEnergyConnector> HBM_ENERGY_CONNECTOR = CapabilityManager.get(new CapabilityToken<>() {});

    @SubscribeEvent
    public static void register(RegisterCapabilitiesEvent event) {
        event.register(IEnergyProvider.class);
        event.register(IEnergyReceiver.class);
        event.register(IEnergyConnector.class);
    }

    public static boolean hasEnergyComponent(BlockEntity be) {
        return be.getCapability(HBM_ENERGY_CONNECTOR).isPresent()
            || be.getCapability(HBM_ENERGY_PROVIDER).isPresent()
            || be.getCapability(HBM_ENERGY_RECEIVER).isPresent();
    }
}
//?}

//? if neoforge {
/*import com.hbm_m.blockentity.BaseHbmBlockEntity;

public class ModCapabilities {
    public static final BlockCapability<IEnergyProvider, Direction> HBM_ENERGY_PROVIDER =
        BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "energy_provider"), IEnergyProvider.class);

    public static final BlockCapability<IEnergyReceiver, Direction> HBM_ENERGY_RECEIVER =
        BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "energy_receiver"), IEnergyReceiver.class);

    public static final BlockCapability<IEnergyConnector, Direction> HBM_ENERGY_CONNECTOR =
        BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "energy_connector"), IEnergyConnector.class);

    public static final ItemCapability<IEnergyProvider, Void> HBM_ITEM_ENERGY_PROVIDER =
        ItemCapability.createVoid(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "item_energy_provider"), IEnergyProvider.class);

    public static final ItemCapability<IEnergyReceiver, Void> HBM_ITEM_ENERGY_RECEIVER =
        ItemCapability.createVoid(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "item_energy_receiver"), IEnergyReceiver.class);

    @SuppressWarnings("unchecked")
    public static void register(RegisterCapabilitiesEvent event) {
        for (var supplier : com.hbm_m.blockentity.ModBlockEntities.BLOCK_ENTITIES) {
            if (!supplier.isPresent()) continue;
            var type = (BlockEntityType<BlockEntity>) supplier.get();

            // 1. Предметы (ItemHandler) — через мост HbmCaps, чтобы сторонняя автоматика
            // получала тот же sided-вид, что и getHbmCapability (а не сырой инвентарь).
            event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, type,
                (be, side) -> com.hbm_m.platform.HbmCaps.query(be, com.hbm_m.platform.HbmCap.ITEM_HANDLER, side)
            );

            // 2. Жидкости (FluidHandler)
            event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK, type,
                (be, side) -> (be instanceof BaseHbmBlockEntity hbm) ? (net.minecraftforge.fluids.capability.IFluidHandler) hbm.getFluidHandler(side) : null
            );

            // 3. Энергия (EnergyStorage)
            event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK, type,
                (be, side) -> {
                    if (be instanceof com.hbm_m.api.energy.WireBlockEntity wire) return wire.getFeStorage();
                    if (be instanceof BaseHbmBlockEntity hbm && !hbm.joinsEnergyNetwork()) return null; // машины без энергии (пресс)
                    return (be instanceof BaseHbmBlockEntity hbm) ? (net.minecraftforge.energy.IEnergyStorage) hbm.getEnergyStorage(side) : null;
                }
            );

            // 4. HBM Custom Energy
            event.registerBlockEntity(HBM_ENERGY_PROVIDER, type, (be, side) -> (be instanceof BaseHbmBlockEntity hbm && !hbm.joinsEnergyNetwork()) ? null : (be instanceof IEnergyProvider p) ? p : null);
            event.registerBlockEntity(HBM_ENERGY_RECEIVER, type, (be, side) -> (be instanceof BaseHbmBlockEntity hbm && !hbm.joinsEnergyNetwork()) ? null : (be instanceof IEnergyReceiver r) ? r : null);
            event.registerBlockEntity(HBM_ENERGY_CONNECTOR, type, (be, side) -> (be instanceof IEnergyConnector c && c.canConnectEnergy(side)) ? c : null);
        }

        registerBatteryItemCaps(event);
    }

    private static void registerBatteryItemCaps(RegisterCapabilitiesEvent event) {
        for (var supplier : com.hbm_m.item.ModItems.ITEMS) {
            if (!supplier.isPresent()) continue;
            net.minecraft.world.item.Item item = supplier.get();

            // Fluid Barrel / Infinite Fluid Barrel: NeoForge-аналог forge initCapabilities.
            if (item instanceof com.hbm_m.item.liquids.FluidBarrelItem) {
                event.registerItem(Capabilities.FluidHandler.ITEM,
                        (stack, ctx) -> new com.hbm_m.item.liquids.FluidBarrelItem.FluidBarrelCapabilityHandler(stack), item);
                continue;
            }
            if (item instanceof com.hbm_m.item.liquids.InfiniteFluidItem infinite) {
                event.registerItem(Capabilities.FluidHandler.ITEM,
                        (stack, ctx) -> new com.hbm_m.item.liquids.InfiniteFluidItem.InfiniteFluidCapabilityHandler(
                                stack, infinite.getTransferRate(), infinite.getFixedFluid()), item);
                continue;
            }
            // Loetlampe (Forge: FillOnlyCapability, nur Befuellen)
            if (item instanceof com.hbm_m.item.tool.ItemBlowtorch blowtorch) {
                event.registerItem(Capabilities.FluidHandler.ITEM,
                        (stack, ctx) -> new com.hbm_m.item.tool.ItemBlowtorch.FillOnlyCapability(stack, blowtorch), item);
                continue;
            }
            // Pipette (Forge: PipetteCapability)
            if (item instanceof com.hbm_m.item.tool.ItemPipette) {
                event.registerItem(Capabilities.FluidHandler.ITEM,
                        (stack, ctx) -> new com.hbm_m.item.tool.ItemPipette.PipetteCapability(stack), item);
                continue;
            }

            // Powered FSB armour: on Forge this came from ModArmorFSBPowered.initCapabilities, which
            // is inside a //? if forge block and therefore absent here - charge slots refused the
            // armour and it could never be charged by a machine.
            if (item instanceof com.hbm_m.powerarmor.ModArmorFSBPowered armor) {
                event.registerItem(HBM_ITEM_ENERGY_PROVIDER, (stack, ctx) ->
                        new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                stack, armor.getMaxCharge(stack), armor.chargeRate, armor.getMaxCharge(stack)), item);
                event.registerItem(HBM_ITEM_ENERGY_RECEIVER, (stack, ctx) ->
                        new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                stack, armor.getMaxCharge(stack), armor.chargeRate, armor.getMaxCharge(stack)), item);
                event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ctx) ->
                        new com.hbm_m.api.energy.LongEnergyWrapper(
                                new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                        stack, armor.getMaxCharge(stack), armor.chargeRate, armor.getMaxCharge(stack))), item);
                continue;
            }

            if (item instanceof com.hbm_m.item.tool.ItemSwordAbilityPower sword) {
                event.registerItem(HBM_ITEM_ENERGY_RECEIVER, (stack, ctx) ->
                        new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                stack, sword.maxPower, sword.chargeRate, 0), item);
                event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ctx) ->
                        new com.hbm_m.api.energy.LongEnergyWrapper(
                                new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                        stack, sword.maxPower, sword.chargeRate, 0)), item);
                continue;
            }

            if (item instanceof com.hbm_m.item.tool.ItemToolAbilityPower tool) {
                event.registerItem(HBM_ITEM_ENERGY_RECEIVER, (stack, ctx) ->
                        new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                stack, tool.maxPower, tool.chargeRate, 0), item);
                event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ctx) ->
                        new com.hbm_m.api.energy.LongEnergyWrapper(
                                new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                        stack, tool.maxPower, tool.chargeRate, 0)), item);
                continue;
            }

            if (!(item instanceof com.hbm_m.item.fekal_electric.ModBatteryItem battery)) continue;

            event.registerItem(HBM_ITEM_ENERGY_PROVIDER, (stack, ctx) ->
                    new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                            stack, battery.getCapacity(), battery.getMaxReceive(), battery.getMaxExtract()), item);
            event.registerItem(HBM_ITEM_ENERGY_RECEIVER, (stack, ctx) ->
                    new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                            stack, battery.getCapacity(), battery.getMaxReceive(), battery.getMaxExtract()), item);

            event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, ctx) ->
                    new com.hbm_m.api.energy.LongEnergyWrapper(
                            new com.hbm_m.api.energy.EnergyCapabilityProvider.ItemEnergyStorage(
                                    stack, battery.getCapacity(), battery.getMaxReceive(), battery.getMaxExtract())), item);
        }
    }

    public static boolean hasEnergyComponent(BlockEntity be) {
        return be instanceof IEnergyConnector
            || be instanceof IEnergyProvider
            || be instanceof IEnergyReceiver;
    }
}
*///?}
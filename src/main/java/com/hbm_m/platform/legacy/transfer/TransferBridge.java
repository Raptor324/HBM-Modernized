package com.hbm_m.platform.legacy.transfer;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.legacy.LegacyCaps;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.access.ItemAccess;

/**
 * [26.x] Verbindet {@link LegacyCaps} mit der Transfer-API: eigene Blöcke nach außen, fremde Blöcke und Items nach innen.
 * Eigene Items (Batterien, Fässer) bietet {@link LegacyItemToTransfer} fremden Maschinen an.
 */
@EventBusSubscriber(modid = RefStrings.MODID)
public final class TransferBridge {

	private TransferBridge() {}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void register(RegisterCapabilitiesEvent event) {
		for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
			if (!isOwn(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type))) continue;
			event.registerBlockEntity(Capabilities.Item.BLOCK, type, (be, side) -> LegacyToTransfer.items(
					LegacyCaps.ITEM_HANDLER_BLOCK.getCapability(be.getLevel(), be.getBlockPos(), be.getBlockState(), be, side)));
			event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, (be, side) -> LegacyToTransfer.fluids(
					LegacyCaps.FLUID_HANDLER_BLOCK.getCapability(be.getLevel(), be.getBlockPos(), be.getBlockState(), be, side)));
			event.registerBlockEntity(Capabilities.Energy.BLOCK, type, (be, side) -> LegacyToTransfer.energy(
					LegacyCaps.ENERGY_BLOCK.getCapability(be.getLevel(), be.getBlockPos(), be.getBlockState(), be, side)));
		}

		Block[] blocks = BuiltInRegistries.BLOCK.stream().filter(b -> !isOwn(BuiltInRegistries.BLOCK.getKey(b))).toArray(Block[]::new);
		event.registerBlock(LegacyCaps.ITEM_HANDLER_BLOCK, (level, pos, state, be, side) -> TransferToLegacy.items(
				Capabilities.Item.BLOCK.getCapability(level, pos, state, be, side)), blocks);
		event.registerBlock(LegacyCaps.FLUID_HANDLER_BLOCK, (level, pos, state, be, side) -> TransferToLegacy.fluids(
				Capabilities.Fluid.BLOCK.getCapability(level, pos, state, be, side)), blocks);
		event.registerBlock(LegacyCaps.ENERGY_BLOCK, (level, pos, state, be, side) -> TransferToLegacy.energy(
				Capabilities.Energy.BLOCK.getCapability(level, pos, state, be, side)), blocks);

		// Eigene Items mit alten Handlern (Batterien, Fässer …) nach außen anbieten, bevor die Gegenrichtung sie überdeckt.
		Item[] ownFluid = BuiltInRegistries.ITEM.stream().filter(i -> event.isItemRegistered(LegacyCaps.FLUID_HANDLER_ITEM, i)
				&& !event.isItemRegistered(Capabilities.Fluid.ITEM, i)).toArray(Item[]::new);
		Item[] ownEnergy = BuiltInRegistries.ITEM.stream().filter(i -> event.isItemRegistered(LegacyCaps.ENERGY_ITEM, i)
				&& !event.isItemRegistered(Capabilities.Energy.ITEM, i)).toArray(Item[]::new);
		if (ownFluid.length > 0) event.registerItem(Capabilities.Fluid.ITEM, (stack, access) -> LegacyItemToTransfer.fluids(access), ownFluid);
		if (ownEnergy.length > 0) event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> LegacyItemToTransfer.energy(access), ownEnergy);

		Item[] items = BuiltInRegistries.ITEM.stream().filter(i -> !event.isItemRegistered(LegacyCaps.FLUID_HANDLER_ITEM, i)
				&& !event.isItemRegistered(LegacyCaps.ENERGY_ITEM, i)).toArray(Item[]::new);
		event.registerItem(LegacyCaps.FLUID_HANDLER_ITEM, (stack, context) -> TransferToLegacy.fluidItem(stack), items);
		event.registerItem(LegacyCaps.ENERGY_ITEM, (stack, context) -> stack.isEmpty() ? null : TransferToLegacy.energy(
				ItemAccess.forStack(stack).getCapability(Capabilities.Energy.ITEM)), items);
	}

	private static boolean isOwn(net.minecraft.resources.ResourceLocation id) {
		return id != null && id.getNamespace().equals(RefStrings.MODID);
	}
}

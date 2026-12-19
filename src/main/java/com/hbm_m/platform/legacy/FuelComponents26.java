package com.hbm_m.platform.legacy;

import com.hbm_m.handler.FuelHandler;
import com.hbm_m.lib.RefStrings;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/**
 * [26.x] Ersatz für {@code FurnaceFuelBurnTimeEvent}: 26.x liest Brennzeiten aus der Item-Komponente
 * {@code COOKING_FUEL}. Die NTM-Brennzeiten aus {@link FuelHandler} werden hier als Default-Komponente gesetzt
 * (konstanter Wert, normale Geschwindigkeit) und gelten damit für alle Öfen.
 */
@EventBusSubscriber(modid = RefStrings.MODID)
public final class FuelComponents26 {

	private FuelComponents26() {
	}

	@SubscribeEvent
	public static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
		FuelHandler.forEachBurnTime((id, ticks) -> BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> {
			CookingFuel fuel = new CookingFuel(new ResolvableInt.Constant(ticks), new ResolvableFloat.Constant(1.0F));
			event.modify(item, (builder, registries, it) -> builder.set(DataComponents.COOKING_FUEL, fuel));
		}));
	}
}

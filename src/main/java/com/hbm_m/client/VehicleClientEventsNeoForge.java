//? if neoforge {
/*package com.hbm_m.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/^* Fahreranzeige der Fahrzeuge unter NeoForge, Gegenstueck zu Ka52ClientEventsForge. ^/
@EventBusSubscriber(value = Dist.CLIENT)
public final class VehicleClientEventsNeoForge {

    private VehicleClientEventsNeoForge() {}

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Post event) {
        Ka52Client.renderHud(event.getGuiGraphics(), com.hbm_m.platform.RenderHooks.getPartialTick());
        PantsirClient.renderHud(event.getGuiGraphics());
        VehicleClient.renderHud(event.getGuiGraphics());
    }
}
*///?}

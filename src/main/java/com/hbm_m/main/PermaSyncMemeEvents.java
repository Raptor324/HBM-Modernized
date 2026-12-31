//? if forge {
package com.hbm_m.main;

import com.hbm_m.network.PermaSyncMemePacket;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Original {@code ModEventHandler.onPlayerTick} (START phase, server): {@code PermaSyncPacket} to the player
 * every tick; here only the "SHITTY MEMES" section ({@link PermaSyncMemePacket}), the remaining sections use
 * dedicated packets in the port (ImpactSyncPacket, ExtPropPacket).
 */
@Mod.EventBusSubscriber(modid = MainRegistry.MOD_ID)
public final class PermaSyncMemeEvents {

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        if (event.player.level().isClientSide) return;
        if (event.player instanceof ServerPlayer player) PermaSyncMemePacket.sendTo(player);
    }

    private PermaSyncMemeEvents() {}
}
//?}

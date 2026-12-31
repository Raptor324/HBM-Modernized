package com.hbm_m.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;

/** Client counterpart to 1.7 {@code world.lastLightningBolt = n}: sky flash for n ticks. */
public final class ClientSkyFlash {

    private ClientSkyFlash() { }

    public static void flash(Level level, int ticks) {
        if (level instanceof ClientLevel cl) cl.setSkyFlashTime(ticks);
    }
}

package com.hbm_m.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;

/**
 * 1:1 {@code ModEventHandlerClient}: key O (fixed, no keybinding) sends the duck throw
 * to the server once per session ({@code AuxButtonPacket 999} -> {@link com.hbm_m.network.DuckC2SPacket}).
 */
public final class DuckKeyHandler {

    private DuckKeyHandler() { }

    public static boolean ducked = false;

    public static void tick(Minecraft mc) {
        if (mc.player == null) {
            // New session/world: reset flag.
            ducked = false;
            return;
        }
        if (!ducked && InputConstants.isKeyDown(mc.getWindow().getWindow(), InputConstants.KEY_O) && mc.screen == null) {
            ducked = true;
            com.hbm_m.client.overlay.OverlayInfoToast.dismiss(com.hbm_m.network.InfoToastPacket.ID_DUCK);
            com.hbm_m.network.DuckC2SPacket.send();
        }
    }
}

package com.hbm_m.client.util;

/** Client language code (original {@code ClientProxy.getLanguageCode}); load client-side only. */
public final class ClientLang {

    private ClientLang() { }

    public static String code() {
        return net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
    }
}

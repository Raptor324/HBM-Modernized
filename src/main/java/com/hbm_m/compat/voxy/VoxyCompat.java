package com.hbm_m.compat.voxy;

import dev.architectury.platform.Platform;

/**
 * Soft-dependency helper for Voxy (zero compile-time Voxy imports; ARR license).
 *
 * <p>Supports native Voxy as well as Roxy runtime-bridged Voxy on both Forge (1.20.1)
 * and NeoForge (1.21.1 / 26.x). Can be disabled via {@code -Dhbm_m.disableVoxy=true}.</p>
 */
public final class VoxyCompat {

    private static Boolean cachedModPresent;

    private VoxyCompat() {}

    public static boolean isModPresent() {
        if (cachedModPresent != null) return cachedModPresent;
        if (Boolean.getBoolean("hbm_m.disableVoxy")) {
            cachedModPresent = false;
            return false;
        }
        boolean present = false;
        try {
            present = Platform.isModLoaded("voxy");
        } catch (Throwable ignored) {}
        if (!present) {
            present = probeClasses();
        }
        cachedModPresent = present;
        return present;
    }

    private static boolean probeClasses() {
        String[] candidates = {
                "me.cortex.voxy.client.core.VoxyRenderSystem",
                "me.cortex.voxy.client.core.IGetVoxyRenderSystem",
                "me.cortex.voxy.client.core.IVoxyRenderSystemHolder"
        };
        ClassLoader cl = VoxyCompat.class.getClassLoader();
        for (String name : candidates) {
            try {
                Class.forName(name, false, cl);
                return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    static void resetCacheForTests() {
        cachedModPresent = null;
    }
}

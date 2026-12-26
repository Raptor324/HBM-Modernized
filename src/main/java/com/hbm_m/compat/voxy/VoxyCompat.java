package com.hbm_m.compat.voxy;

//? if neoforge {
/*import dev.architectury.platform.Platform;
*///?}

/**
 * Soft-dependency helper for Voxy (zero compile-time Voxy imports; ARR license).
 *
 * <p>On MC 1.20.1 Forge, Voxy has no official build and Sinytra Connector + unofficial
 * Fabric ports are unstable because Voxy directly mixins Fabric Sodium and Iris ASTs.
 * Therefore Forge defaults to {@code false} unless explicitly overridden with
 * {@code -Dhbm_m.allowUnsafeVoxyForge=true}.</p>
 */
public final class VoxyCompat {

    private static Boolean cachedModPresent;

    private VoxyCompat() {}

    public static boolean isModPresent() {
        if (cachedModPresent != null) return cachedModPresent;
        boolean present = false;
        //? if forge {
        if (Boolean.getBoolean("hbm_m.allowUnsafeVoxyForge")) {
            present = probeClasses();
        }
        //?} elif neoforge {
        /*try {
            present = Platform.isModLoaded("voxy");
        } catch (Throwable ignored) {}
        if (!present) {
            present = probeClasses();
        }
        *///?}
        cachedModPresent = present;
        return present;
    }

    private static boolean probeClasses() {
        try {
            Class.forName("me.cortex.voxy.client.core.IVoxyRenderSystemHolder");
            return true;
        } catch (Throwable ignored) {}
        try {
            Class.forName("me.cortex.voxy.client.core.IGetVoxyRenderSystem");
            return true;
        } catch (Throwable ignored) {}
        return false;
    }

    static void resetCacheForTests() {
        cachedModPresent = null;
    }
}

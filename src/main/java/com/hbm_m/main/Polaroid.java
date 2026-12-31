package com.hbm_m.main;

import java.util.Random;

/**
 * Port of {@code MainRegistry.polaroidID}: number 1-18 (excluding 4 and 9) rolled at startup,
 * controlling small Easter eggs in many places - e.g. at 11, balefire flashes instead of Muke,
 * different drink tooltips, and "Reda" instead of "Radar". The Polaroid item displays it.
 * {@code generalOverride} corresponds to {@code polaroidOverride} in the config.
 */
public final class Polaroid {

    private Polaroid() {}

    private static int polaroidID = 1;

    static {
        Random rand = new Random();
        polaroidID = rand.nextInt(18) + 1;
        while (polaroidID == 4 || polaroidID == 9) polaroidID = rand.nextInt(18) + 1;
    }

    public static int id() {
        try {
            int o = com.hbm_m.config.ModClothConfig.get().polaroidOverride;
            if (o > 0 && o < 19) return o;
        } catch (Throwable ignored) { }
        return polaroidID;
    }

    public static void set(int id) {
        polaroidID = id;
    }
}

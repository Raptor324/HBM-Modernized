package com.hbm_m.config;

/**
 * 1:1 {@code com.hbm.config.VersatileConfig} (1.7.10): values that depend on multiple toggles (528, LBSM,
 * MachineConfig) simultaneously. {@code getTransmutatorItem} is omitted - the port has no Transmutator.
 */
public final class VersatileConfig {

    static final int minute = 60 * 20;
    static final int hour = 60 * minute;

    private VersatileConfig() { }

    /** Original {@code getSchrabOreChance}: with LBSM {@code schrabRate}, otherwise 1/250. */
    public static int getSchrabOreChance() {
        if (GeneralConfig.lbsm()) return Math.max(1, GeneralConfig.schrabRate);
        return 250;
    }

    /** Original {@code rtgDecay()}. */
    public static boolean rtgDecay() {
        return GeneralConfig.enable528 || MachineConfig.doRTGsDecay;
    }

    /** Original {@code scaleRTGPower()}. */
    public static boolean scaleRTGPower() {
        return GeneralConfig.enable528 || MachineConfig.scaleRTGPower;
    }

    public static int getLongDecayChance() {
        return GeneralConfig.enable528 ? 15 * hour : (GeneralConfig.lbsm() && GeneralConfig.enableLBSMShorterDecay) ? 15 * minute : 3 * hour;
    }

    public static int getShortDecayChance() {
        return GeneralConfig.enable528 ? 3 * hour : (GeneralConfig.lbsm() && GeneralConfig.enableLBSMShorterDecay) ? 3 * minute : 15 * minute;
    }
}

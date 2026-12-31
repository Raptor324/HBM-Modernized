package com.hbm_m.config;

/**
 * Remainder of {@code com.hbm.config.WeaponConfig} (1.7.10), statically bound to {@code ConfigSchema}.
 * dropCell/dropSing/dropCrys/dropDead live in {@link ModClothConfig} (dropSing is named dropSingularity there).
 */
public final class WeaponConfig {

    private WeaponConfig() { }

    /** Original 7.03_ciwsAccuracy. */
    public static int ciwsHitrate = 50;
    /** Original 10.02_dropStar. */
    public static boolean dropStar = true;
}

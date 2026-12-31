package com.hbm_m.platform.legacy;

/**
 * [26.x] Carrier for the legacy NBT type parameter of {@code getList(key, type)} / {@code contains(key, type)},
 * keeping Stonecutter rules {@code mc26_nbt_list}/{@code mc26_nbt_contains} reversible.
 * The type is no longer checked in 26.x.
 */
public final class Nbt {

    private Nbt() {}

    public static String k(String key, int legacyType) {
        return key;
    }
}

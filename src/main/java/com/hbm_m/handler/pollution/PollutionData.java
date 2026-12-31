package com.hbm_m.handler.pollution;

import java.util.Locale;

import com.hbm_m.inventory.fluid.trait.PollutionType;

import net.minecraft.nbt.CompoundTag;

/**
 * 1:1 port of {@code PollutionHandler.PollutionData} (1.7.10): the pollution values of a
 * grid cell, one value per {@link PollutionType}.
 */
public class PollutionData {

    public final float[] pollution = new float[PollutionType.values().length];

    /** Original: the NBT keys are the lowercase enum names. */
    private static String key(PollutionType type) {
        return type.name().toLowerCase(Locale.US);
    }

    public static PollutionData fromNBT(CompoundTag nbt) {
        PollutionData data = new PollutionData();
        for (PollutionType type : PollutionType.values()) {
            data.pollution[type.ordinal()] = nbt.getFloat(key(type));
        }
        return data;
    }

    public void toNBT(CompoundTag nbt) {
        for (PollutionType type : PollutionType.values()) {
            nbt.putFloat(key(type), pollution[type.ordinal()]);
        }
    }

    public float get(PollutionType type) {
        return pollution[type.ordinal()];
    }
}

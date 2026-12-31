package com.hbm_m.compat.sbw;

import com.hbm_m.lib.RefStrings;

import net.minecraft.resources.ResourceLocation;

public enum Brdm2Skin {
    WOODLAND(0, "textures/entity/brdm2/brdm2_woodland.png"),
    DESERT(1, "textures/entity/brdm2/brdm2_desert.png"),
    WINTER(2, "textures/entity/brdm2/brdm2_winter.png");

    private final int id;
    private final ResourceLocation texture;

    Brdm2Skin(int id, String texturePath) {
        this.id = id;
        this.texture = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, texturePath);
    }

    public int getId() {
        return id;
    }

    public ResourceLocation getTexture() {
        return texture;
    }

    public static Brdm2Skin fromOrdinal(int ordinal) {
        Brdm2Skin[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return WOODLAND;
        }
        return values[ordinal];
    }
}

package com.hbm_m.platform.legacy.client.model;

import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] Replacement for the removed {@code net.minecraft.client.resources.model.ModelResourceLocation}.
 * Now serves only as a key for {@link NMeshPartRegistry}; variants are ignored.
 */
public record ModelResourceLocation(ResourceLocation id, String variant) {

    public static ModelResourceLocation inventory(ResourceLocation id) {
        return new ModelResourceLocation(id, "inventory");
    }

    public static ModelResourceLocation standalone(ResourceLocation id) {
        return new ModelResourceLocation(id, "standalone");
    }
}

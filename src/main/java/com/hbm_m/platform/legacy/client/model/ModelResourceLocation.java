package com.hbm_m.platform.legacy.client.model;

import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] Ersatz für das entfernte {@code net.minecraft.client.resources.model.ModelResourceLocation}.
 * Dient nur noch als Schlüssel für {@link NMeshPartRegistry}; Varianten werden ignoriert.
 */
public record ModelResourceLocation(ResourceLocation id, String variant) {

    public static ModelResourceLocation inventory(ResourceLocation id) {
        return new ModelResourceLocation(id, "inventory");
    }

    public static ModelResourceLocation standalone(ResourceLocation id) {
        return new ModelResourceLocation(id, "standalone");
    }
}

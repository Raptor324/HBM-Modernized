package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Parts container (see {@link AbstractMultipartBakedModel}); replaces the identically named type of older versions. */
public class WeaponMultipartBakedModel extends AbstractMultipartBakedModel {

    public WeaponMultipartBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }

    /** Constructor parameter order from older versions (parts, transforms, model ID). */
    public WeaponMultipartBakedModel(Map<String, BakedModel> parts, ItemTransforms transforms, ResourceLocation modelId) {
        this(modelId, parts, transforms);
    }

    /** {@code getModelLocation()} of the old versions. */
    public ResourceLocation getModelLocation() {
        return modelId;
    }
}

package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Part container (see {@link AbstractMultipartBakedModel}); replaces the identically named type from legacy versions. */
public class DoorBakedModel extends AbstractMultipartBakedModel {

    public DoorBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }

    /** Identity of the baked geometry (cache key for door VBOs). */
    public Object geometryToken() {
        return this;
    }
}

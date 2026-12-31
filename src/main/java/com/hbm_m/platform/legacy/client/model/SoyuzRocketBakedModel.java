package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Parts container (see {@link AbstractMultipartBakedModel}); replaces the identically named type of older versions. */
public class SoyuzRocketBakedModel extends AbstractMultipartBakedModel {
    public static final String ROCKET = "Rocket";

    public SoyuzRocketBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }
}

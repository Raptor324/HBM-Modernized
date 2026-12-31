package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Part container (see {@link AbstractMultipartBakedModel}); replaces the identically named type from legacy versions. */
public class ConfiguredMultipartBakedModel extends AbstractMultipartBakedModel {

    public ConfiguredMultipartBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }

    /** No-op on 26.x: the chunk does not draw BER blocks anyway (RenderShape.INVISIBLE). */
    public void applyMachineConfig(java.util.@org.jspecify.annotations.Nullable List<String> itemParts, Object chunkRenderTypes) {
    }
}

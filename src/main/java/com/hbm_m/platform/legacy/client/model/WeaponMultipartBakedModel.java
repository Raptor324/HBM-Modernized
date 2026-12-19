package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Teile-Container (siehe {@link AbstractMultipartBakedModel}); ersetzt den gleichnamigen Typ der alten Versionen. */
public class WeaponMultipartBakedModel extends AbstractMultipartBakedModel {

    public WeaponMultipartBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }

    /** Konstruktor-Reihenfolge der alten Versionen (Teile, Transformationen, Modell-ID). */
    public WeaponMultipartBakedModel(Map<String, BakedModel> parts, ItemTransforms transforms, ResourceLocation modelId) {
        this(modelId, parts, transforms);
    }

    /** {@code getModelLocation()} der alten Versionen. */
    public ResourceLocation getModelLocation() {
        return modelId;
    }
}

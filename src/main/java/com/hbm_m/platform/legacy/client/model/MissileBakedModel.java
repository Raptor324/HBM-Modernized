package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Teile-Container (siehe {@link AbstractMultipartBakedModel}); ersetzt den gleichnamigen Typ der alten Versionen. */
public class MissileBakedModel extends AbstractMultipartBakedModel {

    public MissileBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }

    /** Teile in fester Reihenfolge ohne leeres {@code Base} und ohne Doppelungen durch Gruppen-Aliase. */
    public java.util.List<String> getRenderablePartNames() {
        java.util.Set<BakedModel> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String name : getPartNames()) {
            if ("Base".equals(name) && parts.size() > 1) continue;
            BakedModel part = getPart(name);
            if (part != null && seen.add(part)) out.add(name);
        }
        return out;
    }

    /** Ein Teil unter mehreren Namen wird nur einmal gezeichnet. */
    @Override
    public java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, net.minecraft.util.RandomSource rand) {
        java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> out = new java.util.ArrayList<>();
        for (String name : getRenderablePartNames()) out.addAll(getPart(name).getQuads(state, side, rand));
        return out;
    }
}

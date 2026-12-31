package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.resources.ResourceLocation;

/** [26.x] Parts container (see {@link AbstractMultipartBakedModel}); replaces the identically named type of older versions. */
public class MissileBakedModel extends AbstractMultipartBakedModel {

    public MissileBakedModel(ResourceLocation modelId, Map<String, BakedModel> parts, ItemTransforms transforms) {
        super(modelId, parts, transforms);
    }

    /** Parts in fixed order without an empty {@code Base} and without duplicates from group aliases. */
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

    /** A part listed under multiple names is drawn only once. */
    @Override
    public java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(
            net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side, net.minecraft.util.RandomSource rand) {
        java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> out = new java.util.ArrayList<>();
        for (String name : getRenderablePartNames()) out.addAll(getPart(name).getQuads(state, side, rand));
        return out;
    }
}

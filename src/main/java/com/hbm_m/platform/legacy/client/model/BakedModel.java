package com.hbm_m.platform.legacy.client.model;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] Slim replacement for {@code net.minecraft.client.resources.model.BakedModel}, removed in 26.x.
 *
 * <p>Now only a data carrier for the Nucleus renderers (parts, quads for CPU paths, particle sprite).
 * Minecraft chunk/item rendering on 26.x runs through {@code NMeshModelLoader26}.
 * Stonecutter replaces the import (rule {@code mc26_bakedmodel}).
 */
public interface BakedModel {

    List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand);

    default boolean useAmbientOcclusion() { return true; }

    default boolean isGui3d() { return true; }

    default boolean usesBlockLight() { return true; }

    default boolean isCustomRenderer() { return false; }

    default @Nullable TextureAtlasSprite getParticleIcon() { return null; }

    default ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }

    default ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }

    // --- NeoForge extensions from 1.21.1 (IBakedModelExtension); evaluated on 26.x by LegacyBlockStateModels.

    default List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData data, @Nullable RenderType renderType) {
        return getQuads(state, side, rand);
    }

    default ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data;
    }

    default ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return ChunkRenderTypeSet.all();
    }

    default @Nullable TextureAtlasSprite getParticleIcon(ModelData data) { return getParticleIcon(); }

    BakedModel EMPTY = (state, side, rand) -> List.of();
}

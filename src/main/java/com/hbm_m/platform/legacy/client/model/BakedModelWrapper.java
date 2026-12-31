package com.hbm_m.platform.legacy.client.model;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] Replacement for NeoForge's {@code client.model.BakedModelWrapper} (removed in 26.x): forwards everything to
 * {@link #originalModel}. The mod's model wrappers (connected textures, reeds, tilted machines) build
 * on this; {@link LegacyBlockStateModels} turns it into a {@code DynamicBlockStateModel}. Rule {@code mc26_model_data}.
 */
public abstract class BakedModelWrapper<T extends BakedModel> implements BakedModel {

	protected final T originalModel;

	protected BakedModelWrapper(T originalModel) {
		this.originalModel = originalModel;
	}

	@Override
	public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
		return originalModel.getQuads(state, side, rand);
	}

	@Override
	public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
			ModelData data, @Nullable RenderType renderType) {
		return originalModel.getQuads(state, side, rand, data, renderType);
	}

	@Override
	public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
		return originalModel.getModelData(level, pos, state, data);
	}

	@Override
	public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
		return originalModel.getRenderTypes(state, rand, data);
	}

	@Override
	public boolean useAmbientOcclusion() {
		return originalModel.useAmbientOcclusion();
	}

	@Override
	public boolean isGui3d() {
		return originalModel.isGui3d();
	}

	@Override
	public boolean usesBlockLight() {
		return originalModel.usesBlockLight();
	}

	@Override
	public boolean isCustomRenderer() {
		return originalModel.isCustomRenderer();
	}

	@Override
	public @Nullable TextureAtlasSprite getParticleIcon() {
		return originalModel.getParticleIcon();
	}

	@Override
	public @Nullable TextureAtlasSprite getParticleIcon(ModelData data) {
		return originalModel.getParticleIcon(data);
	}

	@Override
	public ItemTransforms getTransforms() {
		return originalModel.getTransforms();
	}

	@Override
	public ItemOverrides getOverrides() {
		return originalModel.getOverrides();
	}
}

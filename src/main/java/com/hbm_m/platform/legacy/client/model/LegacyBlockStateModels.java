package com.hbm_m.platform.legacy.client.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;

/**
 * [26.x] Adapter between the mod's legacy {@link BakedModel} wrappers and 26.x {@link BlockStateModel}s.
 *
 * <ul>
 * <li>{@link #toLegacy}: read a baked 26.x model as a {@link BakedModel} ({@code getQuads} collects the parts).</li>
 * <li>{@link #toModern}: use a legacy wrapper as a {@link DynamicBlockStateModel}. Per call to
 * {@code collectParts(level, pos, state, …)}, {@code getModelData} and {@code getQuads(…, data, null)} run as before
 * in the chunk builder; the result is a single model part.</li>
 * </ul>
 * Used by {@link LegacyModelMap} (replacement for {@code ModifyBakingResult#getModels()}).
 */
public final class LegacyBlockStateModels {

	private static final Direction[] DIRECTIONS = Direction.values();

	private LegacyBlockStateModels() {}

	public static BakedModel toLegacy(BlockStateModel model) {
		return model instanceof LegacyView view ? view.legacy : new ModernView(model);
	}

	public static BlockStateModel toModern(BakedModel legacy, @Nullable BlockStateModel original, BlockState state) {
		if (legacy instanceof ModernView view) {
			return view.model;
		}
		return new LegacyView(legacy, original, state);
	}

	/** 26.x model read as a {@link BakedModel}. */
	static final class ModernView implements BakedModel {
		final BlockStateModel model;

		ModernView(BlockStateModel model) {
			this.model = model;
		}

		private List<BlockStateModelPart> parts(RandomSource rand) {
			List<BlockStateModelPart> parts = new ArrayList<>();
			model.collectParts(rand, parts);
			return parts;
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
			List<BakedQuad> out = new ArrayList<>();
			for (BlockStateModelPart part : parts(rand)) {
				out.addAll(part.getQuads(side));
			}
			return out;
		}

		@Override
		public boolean useAmbientOcclusion() {
			for (BlockStateModelPart part : parts(RandomSource.create(42L))) {
				if (part.useAmbientOcclusion()) return true;
			}
			return false;
		}

		@Override
		public @Nullable TextureAtlasSprite getParticleIcon() {
			Material.Baked particle = model.particleMaterial();
			return particle != null ? particle.sprite() : null;
		}
	}

	/** Legacy wrapper as a dynamic 26.x model (one instance per block state). */
	static final class LegacyView implements DynamicBlockStateModel {
		final BakedModel legacy;
		private final @Nullable BlockStateModel original;
		private final BlockState state;
		private int flags = -1;

		LegacyView(BakedModel legacy, @Nullable BlockStateModel original, BlockState state) {
			this.legacy = legacy;
			this.original = original;
			this.state = state;
		}

		@Override
		public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState blockState, RandomSource rand,
				List<BlockStateModelPart> parts) {
			ModelData data = legacy.getModelData(level, pos, blockState, ModelData.EMPTY);
			parts.add(part(blockState, rand, data));
		}

		@Override
		public void collectParts(RandomSource rand, List<BlockStateModelPart> parts) {
			parts.add(part(state, rand, ModelData.EMPTY));
		}

		private Part part(BlockState blockState, RandomSource rand, ModelData data) {
			Map<Direction, List<BakedQuad>> culled = new EnumMap<>(Direction.class);
			long seed = rand.nextLong();
			for (Direction d : DIRECTIONS) {
				rand.setSeed(seed);
				culled.put(d, legacy.getQuads(blockState, d, rand, data, null));
			}
			rand.setSeed(seed);
			List<BakedQuad> unculled = legacy.getQuads(blockState, null, rand, data, null);
			return new Part(culled, unculled, legacy.useAmbientOcclusion(), particleMaterial(), flagsOf(culled, unculled));
		}

		@Override
		public Material.Baked particleMaterial() {
			TextureAtlasSprite sprite = legacy.getParticleIcon();
			if (sprite != null) return new Material.Baked(sprite, false);
			return original != null ? original.particleMaterial() : null;
		}

		@Override
		public int materialFlags() {
			if (flags < 0) {
				Part p = part(state, RandomSource.create(42L), ModelData.EMPTY);
				flags = p.materialFlags() | (original != null ? original.materialFlags() : 0);
			}
			return flags;
		}

		private static int flagsOf(Map<Direction, List<BakedQuad>> culled, List<BakedQuad> unculled) {
			int f = 0;
			for (List<BakedQuad> quads : culled.values()) {
				for (BakedQuad q : quads) f |= q.materialInfo().flags();
			}
			for (BakedQuad q : unculled) f |= q.materialInfo().flags();
			return f;
		}
	}

	record Part(Map<Direction, List<BakedQuad>> culled, List<BakedQuad> unculled, boolean ao,
			Material.Baked particle, int flags) implements BlockStateModelPart {

		@Override
		public List<BakedQuad> getQuads(@Nullable Direction side) {
			return side == null ? unculled : culled.getOrDefault(side, List.of());
		}

		@Override
		public boolean useAmbientOcclusion() {
			return ao;
		}

		@Override
		public Material.Baked particleMaterial() {
			return particle;
		}

		@Override
		public int materialFlags() {
			return flags;
		}
	}
}

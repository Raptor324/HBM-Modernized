package com.hbm_m.platform.legacy.client.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;

/**
 * [26.x] Adapter zwischen den alten {@link BakedModel}-Wrappern des Mods und den {@link BlockStateModel}s von 26.x.
 *
 * <ul>
 * <li>{@link #toLegacy}: ein gebackenes 26er-Modell als {@link BakedModel} lesen ({@code getQuads} sammelt die Teile).</li>
 * <li>{@link #toModern}: einen alten Wrapper als {@link DynamicBlockStateModel} einsetzen. Pro Aufruf von
 * {@code collectParts(level, pos, state, …)} laufen {@code getModelData} und {@code getQuads(…, data, null)} wie früher
 * im Chunk-Builder; das Ergebnis ist ein einziger Modellteil.</li>
 * </ul>
 * Benutzt von {@link LegacyModelMap} (Ersatz für {@code ModifyBakingResult#getModels()}).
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

	/** 26er-Modell, gelesen wie ein {@link BakedModel}. */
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

	/** Alter Wrapper als dynamisches 26er-Modell (ein Exemplar pro Blockzustand). */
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

package com.hbm_m.platform.legacy.client.model;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * [26.x] Ersatz für {@code ModelEvent.ModifyBakingResult#getModels()} aus 1.21.1 (Map {@code ModelResourceLocation →
 * BakedModel}). In 26.x gibt es nur noch {@code BlockState → BlockStateModel}; diese Map übersetzt:
 * <ul>
 * <li>Schlüssel {@code ModelResourceLocation(blockId, "a=b,c=d")} ↔ Blockzustände (Variante wie früher, Eigenschaften
 * nach Namen sortiert). {@code inventory}/{@code standalone}-Schlüssel gibt es nicht (Items laufen über
 * Item-Definitionen): {@code get} liefert {@code null}, {@code put} wird ignoriert.</li>
 * <li>Werte: gelesen als {@link BakedModel} ({@link LegacyBlockStateModels#toLegacy}); ein {@code put} setzt den alten
 * Wrapper als {@code DynamicBlockStateModel} ein ({@link LegacyBlockStateModels#toModern}).</li>
 * </ul>
 * Regel {@code mc26_model_map}.
 */
public final class LegacyModelMap extends AbstractMap<Object, BakedModel> {

	private final Map<BlockState, BlockStateModel> models;

	private LegacyModelMap(Map<BlockState, BlockStateModel> models) {
		this.models = models;
	}

	public static LegacyModelMap of(ModelEvent.ModifyBakingResult event) {
		return new LegacyModelMap(event.getBakingResult().blockStateModels());
	}

	/**
	 * Ersatz für {@code ModelManager#getMissingModel()}: Legacy-Lookups ({@code NMeshPartRegistry}) liefern für fehlende
	 * Modelle {@link BakedModel#EMPTY}. Regel {@code mc26_living_layer}.
	 */
	public static BakedModel missingModel(Object minecraft) {
		return BakedModel.EMPTY;
	}

	/** {@code modelManager.getMissingModel()} (Variable statt Minecraft-Instanz). */
	public static BakedModel missingModelOf(Object modelManager) {
		return BakedModel.EMPTY;
	}

	/** Ersatz für {@code BlockModelShaper.stateToModelLocation(state)}. */
	public static ModelResourceLocation stateToModelLocation(BlockState state) {
		return new ModelResourceLocation(BuiltInRegistries.BLOCK.getKey(state.getBlock()), variantOf(state));
	}

	public static String variantOf(BlockState state) {
		List<Property<?>> props = new ArrayList<>(state.getProperties());
		props.sort(Comparator.comparing(Property::getName));
		StringBuilder sb = new StringBuilder();
		for (Property<?> p : props) {
			if (sb.length() > 0) sb.append(',');
			sb.append(p.getName()).append('=').append(valueName(p, state));
		}
		return sb.toString();
	}

	private static <T extends Comparable<T>> String valueName(Property<T> property, BlockState state) {
		return property.getName(state.getValue(property));
	}

	private static List<BlockState> statesFor(Object key) {
		if (!(key instanceof ModelResourceLocation loc)) return List.of();
		String variant = loc.variant();
		if ("inventory".equals(variant) || "standalone".equals(variant)) return List.of();
		ResourceLocation id = loc.id();
		Block block = BuiltInRegistries.BLOCK.getValue(id);
		if (block == Blocks.AIR && !BuiltInRegistries.BLOCK.getKey(Blocks.AIR).equals(id)) return List.of();
		List<BlockState> out = new ArrayList<>(1);
		for (BlockState state : block.getStateDefinition().getPossibleStates()) {
			if (variantOf(state).equals(variant)) out.add(state);
		}
		return out;
	}

	@Override
	public @Nullable BakedModel get(Object key) {
		for (BlockState state : statesFor(key)) {
			BlockStateModel model = models.get(state);
			if (model != null) return LegacyBlockStateModels.toLegacy(model);
		}
		return null;
	}

	@Override
	public boolean containsKey(Object key) {
		return get(key) != null;
	}

	@Override
	public @Nullable BakedModel put(Object key, BakedModel value) {
		BakedModel previous = null;
		for (BlockState state : statesFor(key)) {
			BlockStateModel original = models.get(state);
			if (previous == null && original != null) previous = LegacyBlockStateModels.toLegacy(original);
			models.put(state, LegacyBlockStateModels.toModern(value, original, state));
		}
		return previous;
	}

	@Override
	public Set<Entry<Object, BakedModel>> entrySet() {
		return new AbstractSet<>() {
			@Override
			public Iterator<Entry<Object, BakedModel>> iterator() {
				Iterator<Entry<BlockState, BlockStateModel>> it = models.entrySet().iterator();
				return new Iterator<>() {
					@Override
					public boolean hasNext() {
						return it.hasNext();
					}

					@Override
					public Entry<Object, BakedModel> next() {
						Entry<BlockState, BlockStateModel> e = it.next();
						return new SimpleImmutableEntry<>(stateToModelLocation(e.getKey()),
								LegacyBlockStateModels.toLegacy(e.getValue()));
					}
				};
			}

			@Override
			public int size() {
				return models.size();
			}
		};
	}
}

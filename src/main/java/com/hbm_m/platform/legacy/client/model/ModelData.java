package com.hbm_m.platform.legacy.client.model;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * [26.x] Ersatz für NeoForges {@code client.model.data.ModelData} (in 26.x entfernt). Trägt weltabhängige Daten von
 * {@code BakedModel#getModelData(level, pos, state, data)} zu {@code getQuads(..., data, renderType)}; auf 26.x ruft
 * {@link LegacyBlockStateModels} beides innerhalb von {@code DynamicBlockStateModel#collectParts} auf.
 * Regel {@code mc26_model_data}.
 */
public final class ModelData {

	public static final ModelData EMPTY = new ModelData(Map.of());

	private final Map<ModelProperty<?>, Object> properties;

	private ModelData(Map<ModelProperty<?>, Object> properties) {
		this.properties = properties;
	}

	@SuppressWarnings("unchecked")
	public <T> @Nullable T get(ModelProperty<T> property) {
		return (T) properties.get(property);
	}

	public boolean has(ModelProperty<?> property) {
		return properties.containsKey(property);
	}

	public Set<ModelProperty<?>> getProperties() {
		return properties.keySet();
	}

	public Builder derive() {
		return new Builder(properties);
	}

	public static Builder builder() {
		return new Builder(Map.of());
	}

	public static final class Builder {
		private final Map<ModelProperty<?>, Object> properties;

		private Builder(Map<ModelProperty<?>, Object> initial) {
			this.properties = new IdentityHashMap<>(initial);
		}

		public <T> Builder with(ModelProperty<T> property, T value) {
			properties.put(property, value);
			return this;
		}

		public ModelData build() {
			return properties.isEmpty() ? EMPTY : new ModelData(new IdentityHashMap<>(properties));
		}
	}
}

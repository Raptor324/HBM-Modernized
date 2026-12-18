package com.hbm_m.platform.legacy.client.model;

import java.util.List;

import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * [26.x] Ersatz für NeoForges {@code ChunkRenderTypeSet} (in 26.x entfernt). Der Chunk-Layer ergibt sich in 26.x aus dem
 * Material der Quads (Textur-Transparenz); die Menge wird nur noch mitgeführt. Regel {@code mc26_model_data}.
 */
public record ChunkRenderTypeSet(List<RenderType> types) {

	private static final ChunkRenderTypeSet ALL = new ChunkRenderTypeSet(List.of());
	private static final ChunkRenderTypeSet NONE = new ChunkRenderTypeSet(List.of());

	public static ChunkRenderTypeSet of(RenderType... types) {
		return new ChunkRenderTypeSet(List.of(types));
	}

	public static ChunkRenderTypeSet of(java.util.Collection<RenderType> types) {
		return new ChunkRenderTypeSet(List.copyOf(types));
	}

	public static ChunkRenderTypeSet all() {
		return ALL;
	}

	public static ChunkRenderTypeSet none() {
		return NONE;
	}

	public boolean contains(RenderType type) {
		return this == ALL || types.contains(type);
	}

	public boolean isEmpty() {
		return this == NONE || (this != ALL && types.isEmpty());
	}

	public List<RenderType> asList() {
		return types;
	}
}

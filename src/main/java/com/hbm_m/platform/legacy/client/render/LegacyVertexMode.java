package com.hbm_m.platform.legacy.client.render;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/**
 * [26.x] Replacement for {@code VertexFormat.Mode} (1.21.1). In 26.x it is called {@link PrimitiveTopology} and lives on the
 * {@code RenderPipeline}. Stonecutter rewrites {@code VertexFormat.Mode} to here (rule {@code mc26_vertex_mode}).
 */
public enum LegacyVertexMode {
	LINES(PrimitiveTopology.LINES),
	LINE_STRIP(PrimitiveTopology.DEBUG_LINE_STRIP),
	DEBUG_LINES(PrimitiveTopology.DEBUG_LINES),
	DEBUG_LINE_STRIP(PrimitiveTopology.DEBUG_LINE_STRIP),
	TRIANGLES(PrimitiveTopology.TRIANGLES),
	TRIANGLE_STRIP(PrimitiveTopology.TRIANGLE_STRIP),
	TRIANGLE_FAN(PrimitiveTopology.TRIANGLE_FAN),
	QUADS(PrimitiveTopology.QUADS);

	private final PrimitiveTopology topology;

	LegacyVertexMode(PrimitiveTopology topology) {
		this.topology = topology;
	}

	public PrimitiveTopology topology() {
		return topology;
	}
}

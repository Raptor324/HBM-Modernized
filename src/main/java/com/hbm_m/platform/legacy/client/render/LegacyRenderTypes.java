package com.hbm_m.platform.legacy.client.render;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * [26.x] Die Chunk-Layer-RenderTypes aus 1.21.1 ({@code RenderType.solid()/cutout()/cutoutMipped()/translucent()}),
 * wie sie BERs als Puffer nutzen ({@code buffers.getBuffer(RenderType.solid())}). In 26.x sind Block-Layer
 * {@code ChunkSectionLayer}s; für einzeln gezeichnete Blockmodelle gibt es die „Moving Block“-Typen
 * (Block-Atlas, Lightmap). Regel {@code mc26_chunk_render_types}.
 */
public final class LegacyRenderTypes {

	private LegacyRenderTypes() {}

	public static RenderType solid() {
		return RenderTypes.solidMovingBlock();
	}

	public static RenderType cutout() {
		return RenderTypes.cutoutMovingBlock();
	}

	public static RenderType cutoutMipped() {
		return RenderTypes.cutoutMovingBlock();
	}

	public static RenderType translucent() {
		return RenderTypes.translucentMovingBlock();
	}
}

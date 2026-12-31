package com.hbm_m.platform.legacy.client.render;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * [26.x] The chunk-layer RenderTypes from 1.21.1 ({@code RenderType.solid()/cutout()/cutoutMipped()/translucent()}),
 * as used by BERs for buffers ({@code buffers.getBuffer(RenderType.solid())}). In 26.x, block layers are
 * {@code ChunkSectionLayer}s; for individually drawn block models there are the "Moving Block" types
 * (block atlas, lightmap). Rule {@code mc26_chunk_render_types}.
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

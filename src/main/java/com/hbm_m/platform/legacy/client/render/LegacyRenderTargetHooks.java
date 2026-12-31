package com.hbm_m.platform.legacy.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;

/**
 * [26.x] GL IDs of a {@code RenderTarget} from 1.21.1 ({@code getColorTextureId()}, {@code getDepthTextureId()},
 * {@code frameBufferId}). Framebuffers are managed internally by renderpearl via a cache; {@link #hbm_mFrameBufferId()}
 * therefore returns {@code -1} (comparisons against bound FBOs fail). Interface injection onto
 * {@code RenderTarget} + {@code client.RenderTargetLegacyHooksMixin}; rule {@code mc26_raw_gl}.
 */
public interface LegacyRenderTargetHooks {

	default int getColorTextureId() {
		return LegacyGlTextureHooks.glId(((RenderTarget) (Object) this).getColorTexture());
	}

	default int getDepthTextureId() {
		return LegacyGlTextureHooks.glId(((RenderTarget) (Object) this).getDepthTexture());
	}

	default int hbm_mFrameBufferId() {
		return -1;
	}

	/**
	 * {@code RenderTarget#bindWrite(boolean)} from 1.21.1: in 26.x, renderpearl binds targets per render pass itself; the
	 * call (usually "rebind main target" after custom GL code) is no longer needed.
	 */
	default void bindWrite(boolean setViewport) {
	}
}

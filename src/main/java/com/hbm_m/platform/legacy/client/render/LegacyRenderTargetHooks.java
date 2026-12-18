package com.hbm_m.platform.legacy.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;

/**
 * [26.x] GL-IDs eines {@code RenderTarget} aus 1.21.1 ({@code getColorTextureId()}, {@code getDepthTextureId()},
 * {@code frameBufferId}). Framebuffer verwaltet renderpearl intern über einen Cache; {@link #hbm_mFrameBufferId()}
 * liefert deshalb {@code -1} (Vergleiche mit gebundenen FBOs schlagen fehl). Interface-Injection auf
 * {@code RenderTarget} + {@code client.RenderTargetLegacyHooksMixin}; Regel {@code mc26_raw_gl}.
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
	 * {@code RenderTarget#bindWrite(boolean)} aus 1.21.1: In 26.x bindet renderpearl Ziele pro Render-Pass selbst; der
	 * Aufruf (meist „Hauptziel zurück binden“ nach eigenem GL-Code) entfällt.
	 */
	default void bindWrite(boolean setViewport) {
	}
}

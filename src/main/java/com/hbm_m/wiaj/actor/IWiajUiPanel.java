package com.hbm_m.wiaj.actor;

import java.util.List;

/**
 * Contract for 2D foreground UI panels/cards in WIAJ scenes so {@code WiajLayoutVerifier}
 * can inspect their exact screen-space bounding box and rendered text without duplicating layout math.
 */
public interface IWiajUiPanel {

	/**
	 * Computes the panel's outer screen-space rectangle {@code [left, top, right, bottom]}
	 * in GUI pixels for a viewport of size {@code (screenW, screenH)}.
	 */
	int[] computeScreenRect(int screenW, int screenH);

	/**
	 * Returns all resolved text strings rendered by this panel (for format-error / unresolved-key checks).
	 */
	List<String> getRenderedStrings();

	/**
	 * Whether this panel is intentionally centered over the whole screen (e.g. a full-screen summary card)
	 * and should be exempt from 3D focal-machine occlusion checks.
	 */
	default boolean isBackgroundOcclusionExempt() {
		return false;
	}
}

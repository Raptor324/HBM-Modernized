package com.hbm_m.platform.legacy.client.render;

/**
 * [26.x] Platzhalter für Roh-OpenGL-Pässe, die an entfernten APIs hängen ({@code VertexBuffer},
 * {@code EntityRenderDispatcher#render} mit {@code MultiBufferSource}, {@code RenderType#setupRenderState}).
 * Die Originale sind auf 26.x nicht im Build (siehe {@code mc26CompatExcludes}); Regel {@code mc26_raw_gl_stubs}.
 */
public final class RawGlStubs26 {

	private RawGlStubs26() {}

	/** Das Wärmebild läuft auf 26.x über {@link com.hbm_m.platform.legacy.client.HbmThermalHandler} (PostChain). */
	public static final class RawThermalVision {
		private RawThermalVision() {}

		public static void captureVanillaFrameMatrices(Object projection, Object modelView) {}

		public static void captureFrameMatrices() {}

		public static void destroy() {}

		public static void drawIfReady() {}

		public static boolean isCollectingEntities() {
			return false;
		}

		public static void emitSubMeshes(Object pose, Object texture, Object subMeshes) {}
	}

	/**
	 * Mob-Nachzeichnung der Helmlampe. Ohne erfasste Mobs beleuchtet {@code RawHeadlampLight} sie wie im Original bei
	 * nicht unterstützten Modellen über die Szenenfarbe. TODO(26.x): über {@code LegacyLivingLayer} portieren.
	 */
	public static final class HeadlampMobLayer {
		private HeadlampMobLayer() {}

		public static void install(Object renderer) {}

		public static void beginFrame() {}

		public static boolean isCapturing() {
			return false;
		}

		/** Nie gleich dem Startwert {@code -1} von {@code LampState.helmetFrame}. */
		public static long captureFrame() {
			return 0L;
		}

		public static void endCapture() {}

		public static boolean hasBatches() {
			return false;
		}

		public static void draw(int passLocation, int viewLocation) {}

		public static void destroy() {}
	}

	/**
	 * Atompilz-Maske für {@code RawScreenSpaceLight}; Textur 0 heißt „keine Maske". TODO(26.x): ohne {@code VertexBuffer}
	 * portieren.
	 */
	public static final class NukeCloudMask {
		private NukeCloudMask() {}

		public static void beginFrame() {}

		public static void resetFrame() {}

		public static int getMaskTexture() {
			return 0;
		}

		public static void capturePass(Object camera, float partialTick, double splitSq, boolean filterByDistance, boolean renderFar) {}

		public static void destroy() {}
	}
}

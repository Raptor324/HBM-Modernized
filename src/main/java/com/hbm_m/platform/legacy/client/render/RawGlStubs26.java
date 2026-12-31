package com.hbm_m.platform.legacy.client.render;

/**
 * [26.x] Placeholders for raw OpenGL passes that depend on removed APIs ({@code VertexBuffer},
 * {@code EntityRenderDispatcher#render} with {@code MultiBufferSource}, {@code RenderType#setupRenderState}).
 * The originals are excluded from the 26.x build (see {@code mc26CompatExcludes}); rule {@code mc26_raw_gl_stubs}.
 */
public final class RawGlStubs26 {

	private RawGlStubs26() {}

	/** Thermal vision runs via {@link com.hbm_m.platform.legacy.client.HbmThermalHandler} (PostChain) on 26.x. */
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
	 * Mob outline/re-draw for the headlamp. Without captured mobs, {@code RawHeadlampLight} lights them via the
	 * scene color, matching the original behavior for unsupported models. TODO(26.x): port via {@code LegacyLivingLayer}.
	 */
	public static final class HeadlampMobLayer {
		private HeadlampMobLayer() {}

		public static void install(Object renderer) {}

		public static void beginFrame() {}

		public static boolean isCapturing() {
			return false;
		}

		/** Never equal to the initial value {@code -1} of {@code LampState.helmetFrame}. */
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
	 * Mushroom cloud mask for {@code RawScreenSpaceLight}; texture 0 means "no mask". TODO(26.x): port without {@code VertexBuffer}.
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

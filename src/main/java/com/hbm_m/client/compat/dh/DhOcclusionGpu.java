package com.hbm_m.client.compat.dh;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Distant Horizons compatibility helpers for {@code LongRangePipeline}'s far pass.
 *
 * <p>Direct rendering into DH's FBO was removed because writing geometry there
 * corrupted {@code apply.frag}. This utility exposes the vanilla/DH split boundary
 * ({@link #vanillaFarPlane()}), DH's active {@code DEPTH32F} texture ID
 * ({@link #getDhActiveDepthTextureId()}), and the dither-fade mask distance
 * ({@link #ditherFadeMaskDistance()}) used by {@code DhDepthScope}.</p>
 */
public final class DhOcclusionGpu {

    private DhOcclusionGpu() {}

    /**
     * Near/far content split distance in blocks (not squared).
     *
     * <p>Invariants: must not read {@code RenderSystem.getProjectionMatrix()} (which
     * holds DH/Iris projection during DH events), and must equal the vanilla chunk
     * geometry boundary ({@code (renderDistance + 1) * 16}) rather than the extended
     * projection far plane so mid-range content is tested against DH LODs.</p>
     */
    public static float vanillaFarPlane() {
        return com.hbm_m.client.render.far.LongRangeSpace.vanillaFarPlane();
    }

    /** Cached MethodHandle getter for DH's active {@code DEPTH32F} texture ID. */
    private static MethodHandle dhActiveDepthGetter;
    private static boolean dhDepthFieldInitialized;

    public static int getDhActiveDepthTextureId() {
        if (!dhDepthFieldInitialized) {
            dhDepthFieldInitialized = true;
            try {
                Class<?> c = Class.forName("com.seibel.distanthorizons.core.render.DhApiRenderProxy");
                var f = c.getField("activeOpenGlDhDepthTextureId");
                dhActiveDepthGetter = MethodHandles.publicLookup().unreflectGetter(f)
                        .asType(MethodType.methodType(int.class));
            } catch (Throwable ignored) {}
        }
        if (dhActiveDepthGetter != null) {
            try {
                return (int) dhActiveDepthGetter.invokeExact();
            } catch (Throwable ignored) {}
        }
        return -1;
    }

    /**
     * Upper bound (in blocks) of DH's stochastic dither-fade ring ("Fade Nearby DH LODs").
     *
     * <p>DH discards terrain fragments stochastically via {@code bayerMatrix4x4} over
     * {@code [uClipDistance, 1.5 * uClipDistance]}, leaving sparse depth noise in
     * {@code DEPTH32F} that must be masked out during {@link DhDepthCopy}. Natively,
     * {@code uClipDistance = RenderUtil.getNearClipPlaneInBlocks() + 16}; under
     * Iris LOD override ({@link DhRenderBridge#isIrisLodOverrideActive()}), the
     * {@code +16} offset is omitted.</p>
     *
     * @return mask distance in blocks, or {@code 0} if undefined.
     */
    public static float ditherFadeMaskDistance() {
        float cached = DhClientState.dhFadeMaskDist();
        if (cached >= 0.0F) {
            return cached;
        }
        return computeDitherFadeMaskDistance(
                com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive());
    }

    /**
     * Computes the dither-fade mask distance once per frame (called from {@link DhRenderBridge})
     * so downstream passes ({@link DhDepthCopy}, {@code RawDhDepthCopy}, {@code RawScreenSpaceLight})
     * read the cached value without repeating reflection.
     */
    public static float computeDitherFadeMaskDistance(boolean irisLodOverride) {
        // Exact path: query DH directly via MethodHandle (zero boxing/reflective invoke).
        if (!nearClipBlocksResolved) {
            nearClipBlocksResolved = true;
            try {
                var m = Class.forName("com.seibel.distanthorizons.core.util.RenderUtil")
                        .getMethod("getNearClipPlaneInBlocks");
                nearClipBlocksHandle = MethodHandles.publicLookup().unreflect(m)
                        .asType(MethodType.methodType(float.class));
            } catch (Throwable ignored) {}
        }
        if (nearClipBlocksHandle != null) {
            try {
                float r = (float) nearClipBlocksHandle.invokeExact();
                if (r > 0.0F && Float.isFinite(r)) {
                    float clip = irisLodOverride ? r : r + 16.0F;
                    float mask = 1.5F * clip;
                    return mask > Float.MAX_VALUE ? Float.MAX_VALUE : mask;
                }
            } catch (Throwable ignored) {}
        }
        // Fallback when DH reflection fails: replicate overdrawPrevention table.
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            int rd = mc.options.getEffectiveRenderDistance();
            if (rd <= 0) {
                return 0.0F;
            }
            float overdraw = getOverdrawPreventionConfigValue();
            float ratio;
            if (overdraw >= 0.0F) {
                ratio = Math.max(0.05F, Math.min(1.0F, overdraw));
            } else {
                boolean pack = com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive();
                if (pack || rd <= 2) {
                    ratio = 0.2F;
                } else if (rd <= 4) {
                    ratio = 0.3F;
                } else if (rd <= 6) {
                    ratio = 0.6F;
                } else if (rd <= 10) {
                    ratio = 0.8F;
                } else {
                    ratio = 0.9F;
                }
            }
            float distBlocks = Math.max(1.0F, rd * 16.0F * ratio);
            var win = mc.getWindow();
            float aspect = (float) win.getWidth() / (float) win.getHeight();
            double tanHalfFov = Math.tan(Math.toRadians(35.0));
            double r = distBlocks / Math.sqrt(1.0 + tanHalfFov * tanHalfFov * (aspect * aspect + 1.0));
            double clip = r + (irisLodOverride ? 0.0 : 16.0);
            return 1.5 * clip > Float.MAX_VALUE ? Float.MAX_VALUE : (float) (1.5 * clip);
        } catch (Throwable ignored) {}
        return 0.0F;
    }

    private static MethodHandle nearClipBlocksHandle;
    private static boolean nearClipBlocksResolved;


    /** Cached reflection and 1 Hz value cache for DH's Overdraw Prevention config ({@code < 0} = auto). */
    private static java.lang.reflect.Method overdrawMethod;
    private static java.lang.reflect.Method overdrawGetValueMethod;
    private static Object overdrawConfigProperty;
    private static boolean overdrawResolved;
    private static float cachedOverdrawValue = -1.0F;
    private static long overdrawNextRefreshMs;

    private static float getOverdrawPreventionConfigValue() {
        long now = System.currentTimeMillis();
        if (overdrawResolved && now < overdrawNextRefreshMs) {
            return cachedOverdrawValue;
        }
        overdrawNextRefreshMs = now + 1000L;
        try {
            if (!overdrawResolved) {
                Class<?> cfg = Class.forName("com.seibel.distanthorizons.core.api.external.methods.config.DhApiConfig");
                Object inst = cfg.getField("INSTANCE").get(null);
                Object graphics = cfg.getMethod("graphics").invoke(inst);
                for (java.lang.reflect.Method mm : graphics.getClass().getMethods()) {
                    if (mm.getName().equals("overdrawPreventionRadius")) {
                        overdrawMethod = mm;
                        break;
                    }
                }
                if (overdrawMethod == null) {
                    overdrawResolved = true;
                    return cachedOverdrawValue = -1.0F;
                }
                overdrawConfigProperty = overdrawMethod.invoke(graphics);
                overdrawGetValueMethod = overdrawConfigProperty.getClass().getMethod("getValue");
                overdrawResolved = true;
            }
            Object value = overdrawGetValueMethod.invoke(overdrawConfigProperty);
            return cachedOverdrawValue = value instanceof Number n ? n.floatValue() : -1.0F;
        } catch (Throwable ignored) {}
        return cachedOverdrawValue = -1.0F;
    }
}

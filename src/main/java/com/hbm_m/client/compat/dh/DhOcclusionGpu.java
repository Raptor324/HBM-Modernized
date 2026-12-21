package com.hbm_m.client.compat.dh;

/**
 * Distant Horizons compatibility helpers for {@code EngineHandler}'s far pass.
 *
 * <p>Direct rendering into DH's FBO was removed because writing geometry there
 * corrupted {@code apply.frag}. This utility now exposes only pipeline boundary
 * and depth-texture lookups: {@link #vanillaFarPlane()} and
 * {@link #getDhActiveDepthTextureId()} (for per-pixel occlusion in
 * {@code nuke_cloud}).</p>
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
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            int rd = mc.options.getEffectiveRenderDistance();
            if (rd > 0) return (rd + 1) * 16.0F;
        } catch (Throwable ignored) {}
        return 1280.0F;
    }

    /** Cached reflective field for DH's active {@code DEPTH32F} texture ID. */
    private static java.lang.reflect.Field dhActiveDepthField;
    private static boolean dhDepthFieldInitialized;

    public static int getDhActiveDepthTextureId() {
        if (!dhDepthFieldInitialized) {
            dhDepthFieldInitialized = true;
            try {
                Class<?> c = Class.forName("com.seibel.distanthorizons.core.render.DhApiRenderProxy");
                dhActiveDepthField = c.getField("activeOpenGlDhDepthTextureId");
            } catch (Throwable ignored) {}
        }
        if (dhActiveDepthField != null) {
            try {
                return dhActiveDepthField.getInt(null);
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
        // Exact path: query DH directly via reflection.
        try {
            if (nearClipBlocksMethod == null) {
                nearClipBlocksMethod = Class.forName(
                        "com.seibel.distanthorizons.core.util.RenderUtil").getMethod("getNearClipPlaneInBlocks");
            }
            float r = (Float) nearClipBlocksMethod.invoke(null);
            if (r > 0.0F && Float.isFinite(r)) {
                float clip = DhRenderBridge.isIrisLodOverrideActive() ? r : r + 16.0F;
                float mask = 1.5F * clip;
                return mask > Float.MAX_VALUE ? Float.MAX_VALUE : mask;
            }
        } catch (Throwable ignored) {}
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
            double clip = r + (DhRenderBridge.isIrisLodOverrideActive() ? 0.0 : 16.0);
            return 1.5 * clip > Float.MAX_VALUE ? Float.MAX_VALUE : (float) (1.5 * clip);
        } catch (Throwable ignored) {}
        return 0.0F;
    }

    private static java.lang.reflect.Method nearClipBlocksMethod;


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

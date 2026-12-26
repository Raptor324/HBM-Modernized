package com.hbm_m.client.compat.dh;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

import com.hbm_m.main.MainRegistry;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiRenderPass;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeApplyShaderRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;

/**
 * Official Distant Horizons pipeline bridge via {@link DhApiBeforeApplyShaderRenderEvent}.
 *
 * <p>Replaces the legacy {@code LodRendererMixin}. Captures the active DH frame
 * projection, clip planes, and depth convention before {@code applyToMcTexture}
 * and publishes them to {@link DhClientState}. Only touched when DH is loaded
 * (safe with {@code compileOnly} dependency).</p>
 */
@OnlyIn(Dist.CLIENT)
public final class DhRenderBridge extends DhApiBeforeApplyShaderRenderEvent {

    private static volatile boolean registered = false;
    private static int registerCheckTick = 0;
    private static final Matrix4f scratchDhProj = new Matrix4f();

    private DhRenderBridge() {}

    /**
     * Idempotently binds the event listener. Called lazily from {@code ClientSetup}
     * and each client tick from {@code EngineHandler} because DH recreates its DI
     * event registry during initialization (after resource load).
     */
    public static void tryRegister() {
        if (!com.hbm_m.compat.dh.DhCompat.isModPresent()) return;
        // Once bound, only verify the DH registry at 1 Hz (every 20 ticks) instead of every tick.
        if (registered && (++registerCheckTick % 20) != 0) return;
        synchronized (DhRenderBridge.class) {
            try {
                if (registered && isStillBound()) return;
                DhApi.events.bind(DhApiBeforeApplyShaderRenderEvent.class, new DhRenderBridge());
                if (!registered) {
                    MainRegistry.LOGGER.info("HBM: DH render bridge bound to DhApiBeforeApplyShaderRenderEvent");
                } else {
                    // DH registry was recreated/cleared; re-bound.
                    firedOnce = false;
                    MainRegistry.LOGGER.info("HBM: DH render bridge re-bound (registry was reset by DH init)");
                }
                registered = true;
            } catch (Throwable t) {
                // Defer silently if DH is not ready yet; retried on next tick.
                MainRegistry.LOGGER.debug("HBM: DH bridge bind deferred: {}", t.toString());
            }
        }
    }

    private static boolean isStillBound() {
        try {
            for (Object listener : DhApi.events.getAll(DhApiBeforeApplyShaderRenderEvent.class)) {
                if (listener instanceof DhRenderBridge) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    @Override
    public boolean removeAfterFiring() {
        return false;
    }

    @Override
    public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> param) {
        try {
            DhApiRenderParam rp = param.value;
            if (rp == null) return;
            if (com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isRenderingShadowPass()) {
                return;
            }
            if (!firedOnce) {
                firedOnce = true;
                MainRegistry.LOGGER.info("HBM: DH bridge event firing, pass={}, proj={}",
                        rp.renderPass, rp.dhProjectionMatrix != null ? "ok" : "null");
            }
            // Skip TRANSPARENT pass (deferred water) to avoid duplicate event handling.
            if (rp.renderPass == EDhApiRenderPass.TRANSPARENT) return;

            if (++frameLogCounter % 600 == 1) {
                MainRegistry.LOGGER.debug("HBM bridge frame #{}: pass={}, proj={}",
                        frameLogCounter, rp.renderPass, rp.dhProjectionMatrix != null ? "ok" : "null");
            }

            Matrix4f dhProj = toJoml(rp.dhProjectionMatrix);
            if (dhProj == null) return;

            // Record DH frame state and projection only; writing directly to DH's FBO
            // corrupts apply.frag compositing. Far content renders in EngineHandler (AFTER_WEATHER).
            // API 7.3 supplies the raster projection and its render definition together.
            Boolean direction = reverseZFromEventParam(rp);
            boolean reverseDepth = direction != null
                    ? logDepthConvention(direction, "eventParam.renderDefinition")
                    : legacyReverseDepth();
            float near = rp.nearClipPlane;
            float far = rp.farClipPlane;
            boolean irisOverride = isIrisLodOverrideActive();
            if (direction == null) {
                // Older API events can carry a forward matrix with unclamped planes.
                float[] planes = irisOverride ? null : resolveNativeRenderPlanes();
                if (planes != null) {
                    near = planes[0];
                    far = planes[1];
                }
                if (!(near > 0 && far > near)) return;
                dhProj.m22(reverseDepth ? near / (far - near) : (far + near) / (near - far))
                        .m32(reverseDepth ? far * near / (far - near) : 2 * far * near / (near - far));
            } else {
                near = dhProj.m32() / (reverseDepth ? dhProj.m22() + 1 : dhProj.m22() - 1);
            }
            float fadeMaskDist = DhOcclusionGpu.computeDitherFadeMaskDistance(irisOverride);
            DhClientState.recordFrame(dhProj, near, far, reverseDepth, fadeMaskDist);
            if (++clipDiagCounter % 600 == 1) {
                MainRegistry.LOGGER.debug(
                        "HBM DH depth clips: rp=(near={}, far={}), eventProjection={}, reverseZ={}, decode=(near={}, far={})",
                        String.format("%.2f", rp.nearClipPlane), String.format("%.2f", rp.farClipPlane),
                        direction != null,
                        reverseDepth,
                        String.format("%.2f", near), String.format("%.2f", far));
            }
        } catch (Throwable t) {
            // Never fail DH rendering; log full stack once, then throttle.
            if (errorCount++ == 0) {
                MainRegistry.LOGGER.warn("HBM DH bridge render failed (first occurrence):", t);
            } else if (errorCount % 600 == 0) {
                MainRegistry.LOGGER.warn("HBM DH bridge render still failing (x{}): {}", errorCount, t.toString());
            }
        }
    }

    private static long errorCount = 0;
    private static volatile boolean firedOnce = false;
    private static long frameLogCounter = 0;
    private static long clipDiagCounter = 0;

    // -- Iris DH-compat override detection -------------------------------------

    // Cache reflective Method/Field handles only; Iris recreates pipeline,
    // DHCompat, and DHCompatInternal instances on every pack reload.
    private static Class<?> lastPipelineClass;
    private static java.lang.reflect.Method dhGetDHCompat;
    private static Class<?> lastDhCompatClass;
    private static java.lang.reflect.Method dhGetInstance;
    private static Class<?> lastInternalClass;
    private static java.lang.reflect.Field dhCompatShouldOverrideField;

    /**
     * Returns {@code true} when Iris renders LODs via its DH-compat programs
     * rather than DH's native terrain shader. In that mode DH builds the LOD
     * projection from unclamped {@code rp.nearClipPlane}/{@code rp.farClipPlane}
     * (without clamping {@code near} to 7.5), so {@code DEPTH32F} decoding must
     * use those raw planes.
     *
     * <p>Re-resolves {@code DHCompatInternal.shouldOverride} per call because
     * Iris recreates {@code DHCompatInternal} on every pipeline reload. Falls
     * back to {@code isExternalShaderActive()} if reflection fails.</p>
     */
    public static boolean isIrisLodOverrideActive() {
        if (!com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive()) {
            return false;
        }
        try {
            Object pipeline = com.hbm_m.client.render.shader.IrisReflectionBridge.getLivePipeline();
            if (pipeline == null) {
                return false;
            }
            Class<?> pipeCls = pipeline.getClass();
            if (dhGetDHCompat == null || pipeCls != lastPipelineClass) {
                dhGetDHCompat = pipeCls.getMethod("getDHCompat");
                dhGetDHCompat.setAccessible(true);
                lastPipelineClass = pipeCls;
            }
            Object dhCompat = dhGetDHCompat.invoke(pipeline);
            if (dhCompat == null) {
                return false;
            }
            Class<?> compatCls = dhCompat.getClass();
            if (dhGetInstance == null || compatCls != lastDhCompatClass) {
                dhGetInstance = compatCls.getMethod("getInstance");
                dhGetInstance.setAccessible(true);
                lastDhCompatClass = compatCls;
            }
            Object internal = dhGetInstance.invoke(dhCompat);
            if (internal == null) {
                return false;
            }
            Class<?> internalCls = internal.getClass();
            if (dhCompatShouldOverrideField == null || internalCls != lastInternalClass) {
                dhCompatShouldOverrideField = internalCls.getField("shouldOverride");
                dhCompatShouldOverrideField.setAccessible(true);
                lastInternalClass = internalCls;
            }
            return dhCompatShouldOverrideField.getBoolean(internal);
        } catch (Throwable ignored) {}
        return com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive();
    }

    /**
     * Determines whether DH 3.3.1+ renders LOD depth in {@code REVERSE_Z}
     * (near=1, sky=0) using a 3-tier priority order evaluated per frame:
     * <ol>
     *   <li>{@code rp.renderDefinition} on {@link DhApiRenderParam} (DH API 7.3.0+,
     *       hot-swappable rendering definitions where {@code RenderUtil.RENDER_DEF}
     *       was removed).</li>
     *   <li>Static {@code RenderUtil.RENDER_DEF} / {@code RENDER_API_DEF}
     *       (DH 3.3.1–3.3.4).</li>
     *   <li>DH mod version fallback ({@code >= 3.3.1} without external shaderpack).</li>
     * </ol>
     * Supports both {@code getRenderDepth()} (DH &lt;= 3.3.1) and
     * {@code getDepthDirection()} (DH &gt;= 3.3.2), comparing enum {@code name()}
     * to avoid cross-version enum package moves. Note: {@code rp.dhProjectionMatrix}
     * is a forward-Z copy with raw clip planes and cannot be used to infer reverse-Z.
     */
    private static boolean legacyReverseDepth() {
        Boolean fromStatic = reverseZFromRenderUtilStatic();
        if (fromStatic != null) {
            return logDepthConvention(fromStatic, "RenderUtil.RENDER_DEF");
        }
        boolean fallback = isDhVersionAtLeast(3, 3, 1)
                && !com.hbm_m.client.render.shader.ShaderCompatibilityDetector.isExternalShaderActive();
        return logDepthConvention(fallback, "version>=3.3.1 fallback");
    }

    /** Logs changes in depth convention or detection source. */
    private static boolean logDepthConvention(boolean reverse, String source) {
        if (reverse != lastReverseDepth || !source.equals(lastReverseSource)) {
            lastReverseDepth = reverse;
            lastReverseSource = source;
            MainRegistry.LOGGER.info("HBM DH depth convention: {} (source: {})",
                    reverse ? "REVERSE_Z" : "FORWARD_Z", source);
        }
        return reverse;
    }

    private static String lastReverseSource = "(none)";

    // -- 1) rp.renderDefinition (DH API 7.3.0+) ----------------------------------
    // Cache Field/Method handles only; rendering definitions support hot swapping.
    private static Class<?> lastParamClass;
    private static java.lang.reflect.Field renderDefinitionField;
    private static Class<?> lastDefinitionClass;
    private static java.lang.reflect.Method definitionDepthMethod;

    /** Returns {@code null} if unavailable on this DH build or frame. */
    private static Boolean reverseZFromEventParam(DhApiRenderParam rp) {
        if (rp == null) {
            return null;
        }
        try {
            Class<?> rpCls = rp.getClass();
            if (rpCls != lastParamClass) {
                lastParamClass = rpCls;
                renderDefinitionField = null;
                // DH <= 3.3.4 does not expose renderDefinition on event params.
                try {
                    renderDefinitionField = rpCls.getField("renderDefinition");
                } catch (NoSuchFieldException ignored) {}
            }
            if (renderDefinitionField == null) {
                return null;
            }
            Object def = renderDefinitionField.get(rp);
            if (def == null) {
                return null;
            }
            Class<?> defCls = def.getClass();
            if (defCls != lastDefinitionClass) {
                lastDefinitionClass = defCls;
                try {
                    definitionDepthMethod = defCls.getMethod("getDepthDirection");
                } catch (NoSuchMethodException ignored) {
                    definitionDepthMethod = defCls.getMethod("getRenderDepth");
                }
            }
            Object depth = definitionDepthMethod.invoke(def);
            return depth instanceof Enum<?> e ? (Boolean) "REVERSE_Z".equals(e.name()) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // -- 2) Static RenderUtil.RENDER_DEF / RENDER_API_DEF (DH 3.3.1-3.3.4) --------

    /** Returns {@code null} if unavailable on this DH build or frame. */
    private static Boolean reverseZFromRenderUtilStatic() {
        try {
            if (reverseDefField == null) {
                Class<?> renderUtil = Class.forName("com.seibel.distanthorizons.core.util.RenderUtil");
                try {
                    reverseDefField = renderUtil.getDeclaredField("RENDER_DEF");
                } catch (NoSuchFieldException ignored) {}
                if (reverseDefField == null) {
                    try {
                        reverseDefField = renderUtil.getDeclaredField("RENDER_API_DEF");
                    } catch (NoSuchFieldException ignored) {}
                }
                if (reverseDefField == null) {
                    return null; // Field absent on DH 3.2.x and newer hot-swap builds.
                }
                reverseDefField.setAccessible(true);
                Class<?> defClass = Class.forName(
                        "com.seibel.distanthorizons.core.wrapperInterfaces.render.AbstractDhRenderApiDefinition");
                // DH <= 3.3.1 -> getRenderDepth(); DH >= 3.3.2 -> getDepthDirection().
                try {
                    reverseDepthMethod = defClass.getMethod("getRenderDepth");
                } catch (NoSuchMethodException ignored) {
                    reverseDepthMethod = defClass.getMethod("getDepthDirection");
                }
            }
            Object def = reverseDefField.get(null);
            if (def == null) {
                return null; // DH not initialized yet; fall through to next source.
            }
            Object depth = reverseDepthMethod.invoke(def);
            return depth instanceof Enum<?> e ? (Boolean) "REVERSE_Z".equals(e.name()) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static java.lang.reflect.Field reverseDefField;
    private static java.lang.reflect.Method reverseDepthMethod;
    private static boolean lastReverseDepth;

    // -- 3) Version fallback ----------------------------------------------------

    /**
     * Returns {@code true} if the installed DH mod version is at least
     * {@code major.minor.patch} (parses leading numeric components).
     */
    private static boolean isDhVersionAtLeast(int major, int minor, int patch) {
        try {
            String version = dev.architectury.platform.Platform.getMod("distanthorizons").getVersion();
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").matcher(version);
            if (!m.find()) {
                return false;
            }
            int[] v = {
                    Integer.parseInt(m.group(1)),
                    m.group(2) != null ? Integer.parseInt(m.group(2)) : 0,
                    m.group(3) != null ? Integer.parseInt(m.group(3)) : 0
            };
            if (v[0] != major) return v[0] > major;
            if (v[1] != minor) return v[1] > minor;
            return v[2] >= patch;
        } catch (Throwable ignored) {}
        return false;
    }

    // -- Native DH render clip planes ------------------------------------------

    private static java.lang.reflect.Method nearClipBlocksMethod;
    private static java.lang.reflect.Method heightOverrideMethod;
    private static java.lang.reflect.Method farClipMethod;
    private static boolean nativePlanesResolved;

    /**
     * Returns the clip planes {@code {near, far}} actually used by native DH to
     * rasterize LOD depth this frame, replicating {@code RenderUtil.setDhProjectionMatrix}'s
     * {@code min(near, 7.5f)} clamp when height-based override is inactive.
     * {@code rp.nearClipPlane} carries the unclamped value, which would mis-decode
     * reverse-Z depth when {@code near > 7.5}.
     *
     * @return {@code {near, far}}, or {@code null} if reflection fails.
     */
    private static float[] resolveNativeRenderPlanes() {
        if (!nativePlanesResolved) {
            nativePlanesResolved = true;
            try {
                Class<?> renderUtil = Class.forName("com.seibel.distanthorizons.core.util.RenderUtil");
                nearClipBlocksMethod = renderUtil.getMethod("getNearClipPlaneInBlocks");
                farClipMethod = renderUtil.getMethod("getFarClipPlaneDistanceInBlocks");
                try {
                    heightOverrideMethod = renderUtil.getMethod("getHeightBasedNearClipOverrideBlockDistance");
                } catch (NoSuchMethodException ignored) {}
            } catch (Throwable t) {
                MainRegistry.LOGGER.debug("HBM DH native planes reflection unavailable: {}", t.toString());
                return null;
            }
        }
        try {
            float near = (Float) nearClipBlocksMethod.invoke(null);
            // Clamp only when height-based override is inactive, matching DH.
            if (heightOverrideMethod != null) {
                float override = (Float) heightOverrideMethod.invoke(null);
                if (override == -1.0F) {
                    near = Math.min(near, 7.5F);
                }
            } else {
                near = Math.min(near, 7.5F);
            }
            float far = (Float) farClipMethod.invoke(null);
            if (near > 0.0F && far > near && Float.isFinite(near) && Float.isFinite(far)) {
                return new float[] {near, far};
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Converts {@link com.seibel.distanthorizons.api.objects.math.DhApiMat4f}
     * (stored transposed relative to JOML) into a {@link Matrix4f}.
     */
    private static Matrix4f toJoml(com.seibel.distanthorizons.api.objects.math.DhApiMat4f m) {
        if (m == null) return null;
        return scratchDhProj.set(
                m.m00, m.m10, m.m20, m.m30,
                m.m01, m.m11, m.m21, m.m31,
                m.m02, m.m12, m.m22, m.m32,
                m.m03, m.m13, m.m23, m.m33);
    }
}

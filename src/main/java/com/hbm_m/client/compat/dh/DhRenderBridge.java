package com.hbm_m.client.compat.dh;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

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
        if (com.hbm_m.world.lod.MachineLod.ENABLED) {
            DhMultiblockChunkHook.tryRegister();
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
            Object renderDef = readRenderDefinition(rp);
            Boolean direction = reverseZFromDefinition(renderDef);
            boolean irisOverride = isIrisLodOverrideActive();
            boolean reverseDepth = direction != null
                    ? logDepthConvention(direction, "eventParam.renderDefinition")
                    : legacyReverseDepth();
            boolean zeroToOne = !irisOverride && zeroToOneFromDefinition(renderDef);
            float near = rp.nearClipPlane;
            float far = rp.farClipPlane;
            if (irisOverride) {
                // Iris 1.8.x / Oculus 1.8.x LodRendererEvents$13 ignores rp.dhProjectionMatrix and
                // rasterizes DH LODs with new Matrix4f().setPerspective(..., rp.nearClipPlane, rp.farClipPlane)
                // (unclamped nearClipPlane, which also scales dynamically with camera speed in DH 3.4+/3.5+
                // via reduceOverdrawWithFastMovement). Always rebuild m22/m32 from rp.nearClipPlane/farClipPlane
                // instead of trusting DH's 7.5f-clamped rp.dhProjectionMatrix.
                if (!(near > 0.0F && far > near)) return;
                dhProj.m22(reverseDepth ? near / (far - near) : (far + near) / (near - far))
                        .m32(reverseDepth ? far * near / (far - near) : 2.0F * far * near / (near - far));
            } else if (direction == null) {
                // Older API events can carry a forward matrix with unclamped planes.
                float[] planes = resolveNativeRenderPlanes();
                if (planes != null) {
                    near = planes[0];
                    far = planes[1];
                }
                if (!(near > 0.0F && far > near)) return;
                dhProj.m22(reverseDepth ? near / (far - near) : (far + near) / (near - far))
                        .m32(reverseDepth ? far * near / (far - near) : 2.0F * far * near / (near - far));
            } else {
                // Native DH API 7.3+ (without Iris LOD override): rp.dhProjectionMatrix already holds
                // the exact clamped clip planes and depth convention used to rasterize uDhDepthTex.
                if (zeroToOne) {
                    near = reverseDepth ? (dhProj.m32() / (dhProj.m22() + 1.0F)) : (dhProj.m32() / dhProj.m22());
                } else {
                    near = dhProj.m32() / (reverseDepth ? dhProj.m22() + 1.0F : dhProj.m22() - 1.0F);
                }
                if (!(near > 0.0F && far > near && Float.isFinite(near))) {
                    near = Math.min(rp.nearClipPlane, 7.5F);
                }
            }
            float fadeMaskDist = DhOcclusionGpu.computeDitherFadeMaskDistance(irisOverride);
            DhClientState.recordFrame(dhProj, near, far, reverseDepth, zeroToOne, fadeMaskDist);
            if (++clipDiagCounter % 60 == 1) {
                refreshQualityConfig();
            }
            if (clipDiagCounter % 600 == 1) {
                MainRegistry.LOGGER.debug(
                        "HBM DH depth clips: rp=(near={}, far={}), irisOverride={}, eventProjection={}, reverseZ={}, zeroToOne={}, decode=(near={}, far={})",
                        String.format("%.2f", rp.nearClipPlane), String.format("%.2f", rp.farClipPlane),
                        irisOverride, direction != null, reverseDepth, zeroToOne,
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

    private static void refreshQualityConfig() {
        try {
            if (DhApi.Delayed.configs == null || DhApi.Delayed.configs.graphics() == null) return;
            var graphics = DhApi.Delayed.configs.graphics();
            var hq = graphics.horizontalQuality().getValue();
            var maxRes = graphics.maxHorizontalResolution().getValue();
            if (hq != null && maxRes != null) {
                DhClientState.recordQualityConfig(hq.distanceUnitInBlocks * 16.0, hq.quadraticBase, maxRes.detailLevel);
            }
        } catch (Throwable ignored) {}
    }

    // -- Iris DH-compat override detection -------------------------------------

    // Cache MethodHandles only; Iris recreates pipeline,
    // DHCompat, and DHCompatInternal instances on every pack reload.
    private static Class<?> lastPipelineClass;
    private static MethodHandle dhGetDHCompatHandle;
    private static Class<?> lastDhCompatClass;
    private static MethodHandle dhGetInstanceHandle;
    private static Class<?> lastInternalClass;
    private static MethodHandle dhCompatShouldOverrideHandle;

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
            if (dhGetDHCompatHandle == null || pipeCls != lastPipelineClass) {
                var m = pipeCls.getMethod("getDHCompat");
                m.setAccessible(true);
                dhGetDHCompatHandle = MethodHandles.lookup().unreflect(m)
                        .asType(MethodType.methodType(Object.class, Object.class));
                lastPipelineClass = pipeCls;
            }
            Object dhCompat = dhGetDHCompatHandle.invokeExact(pipeline);
            if (dhCompat == null) {
                return false;
            }
            Class<?> compatCls = dhCompat.getClass();
            if (dhGetInstanceHandle == null || compatCls != lastDhCompatClass) {
                var m = compatCls.getMethod("getInstance");
                m.setAccessible(true);
                dhGetInstanceHandle = MethodHandles.lookup().unreflect(m)
                        .asType(MethodType.methodType(Object.class, Object.class));
                lastDhCompatClass = compatCls;
            }
            Object internal = dhGetInstanceHandle.invokeExact(dhCompat);
            if (internal == null) {
                return false;
            }
            Class<?> internalCls = internal.getClass();
            if (dhCompatShouldOverrideHandle == null || internalCls != lastInternalClass) {
                var f = internalCls.getField("shouldOverride");
                f.setAccessible(true);
                dhCompatShouldOverrideHandle = MethodHandles.lookup().unreflectGetter(f)
                        .asType(MethodType.methodType(boolean.class, Object.class));
                lastInternalClass = internalCls;
            }
            return (boolean) dhCompatShouldOverrideHandle.invokeExact(internal);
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
    // Cache MethodHandles only; rendering definitions support hot swapping.
    private static Class<?> lastParamClass;
    private static MethodHandle renderDefinitionGetter;
    private static Class<?> lastDefinitionClass;
    private static MethodHandle definitionDepthHandle;
    private static MethodHandle definitionDepthRangeHandle;
    private static boolean definitionDepthRangeResolved;

    private static Object readRenderDefinition(DhApiRenderParam rp) {
        if (rp == null) return null;
        try {
            Class<?> rpCls = rp.getClass();
            if (rpCls != lastParamClass) {
                lastParamClass = rpCls;
                renderDefinitionGetter = null;
                // DH <= 3.3.4 does not expose renderDefinition on event params.
                try {
                    var f = rpCls.getField("renderDefinition");
                    renderDefinitionGetter = MethodHandles.publicLookup().unreflectGetter(f)
                            .asType(MethodType.methodType(Object.class, Object.class));
                } catch (NoSuchFieldException ignored) {}
            }
            if (renderDefinitionGetter == null) return null;
            return renderDefinitionGetter.invokeExact((Object) rp);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Returns {@code true} if {@code def.getDepthRange()} is {@code ZERO_TO_POS_ONE}. */
    private static boolean zeroToOneFromDefinition(Object def) {
        if (def == null) {
            return false;
        }
        try {
            if (!definitionDepthRangeResolved || def.getClass() != lastDefinitionClass) {
                definitionDepthRangeResolved = true;
                definitionDepthRangeHandle = null;
                try {
                    var m = def.getClass().getMethod("getDepthRange");
                    definitionDepthRangeHandle = MethodHandles.publicLookup().unreflect(m)
                            .asType(MethodType.methodType(Object.class, Object.class));
                } catch (NoSuchMethodException ignored) {}
            }
            if (definitionDepthRangeHandle == null) {
                return false;
            }
            Object range = definitionDepthRangeHandle.invokeExact(def);
            return range instanceof Enum<?> e && "ZERO_TO_POS_ONE".equals(e.name());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Returns {@code null} if unavailable on this DH build or frame. */
    private static Boolean reverseZFromDefinition(Object def) {
        if (def == null) {
            return null;
        }
        try {
            Class<?> defCls = def.getClass();
            if (defCls != lastDefinitionClass) {
                lastDefinitionClass = defCls;
                definitionDepthRangeResolved = false;
                java.lang.reflect.Method m;
                try {
                    m = defCls.getMethod("getDepthDirection");
                } catch (NoSuchMethodException ignored) {
                    m = defCls.getMethod("getRenderDepth");
                }
                definitionDepthHandle = MethodHandles.publicLookup().unreflect(m)
                        .asType(MethodType.methodType(Object.class, Object.class));
            }
            if (definitionDepthHandle == null) {
                return null;
            }
            Object depth = definitionDepthHandle.invokeExact(def);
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

    private static MethodHandle nearClipBlocksHandle;
    private static MethodHandle heightOverrideHandle;
    private static MethodHandle farClipHandle;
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
                var lookup = MethodHandles.publicLookup();
                nearClipBlocksHandle = lookup.unreflect(renderUtil.getMethod("getNearClipPlaneInBlocks"))
                        .asType(MethodType.methodType(float.class));
                farClipHandle = lookup.unreflect(renderUtil.getMethod("getFarClipPlaneDistanceInBlocks"))
                        .asType(MethodType.methodType(float.class));
                try {
                    heightOverrideHandle = lookup.unreflect(renderUtil.getMethod("getHeightBasedNearClipOverrideBlockDistance"))
                            .asType(MethodType.methodType(float.class));
                } catch (NoSuchMethodException ignored) {}
            } catch (Throwable t) {
                MainRegistry.LOGGER.debug("HBM DH native planes reflection unavailable: {}", t.toString());
                return null;
            }
        }
        if (nearClipBlocksHandle == null || farClipHandle == null) return null;
        try {
            float near = (float) nearClipBlocksHandle.invokeExact();
            // Clamp only when height-based override is inactive, matching DH.
            if (heightOverrideHandle != null) {
                float override = (float) heightOverrideHandle.invokeExact();
                if (override == -1.0F) {
                    near = Math.min(near, 7.5F);
                }
            } else {
                near = Math.min(near, 7.5F);
            }
            float far = (float) farClipHandle.invokeExact();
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

    // -- Pre-frame DH camera speed sync for Iris/Oculus -----------------------
    //
    // Iris 1.8.x caches dhProjection / dhProjectionInverse / dhNearPlane once per frame in
    // IrisRenderingPipeline.beginLevelRendering() -> customUniforms.update(), BEFORE DH runs
    // ClientApi.renderLodLayer(false) (which updates cameraSpeedRollingAverage every 50 ms).
    // When DH's reduceOverdrawWithFastMovement is enabled (default), updating speed mid-frame
    // changes RenderUtil.getNearClipPlaneInBlocks() between customUniforms (used by dh_terrain
    // and deferred/composite passes) and LodRendererEvents$13 (used by dh_water via
    // gl_ProjectionMatrix / iris_ProjectionMatrix, plus DhRenderBridge). When near shrinks,
    // dh_water fails GL_LESS against dh_terrain's riverbed for 1 frame every 50 ms (20 Hz
    // water/shadow strobe). Running the exact 50 ms speed sample at beginLevelRendering HEAD
    // and holding DH's mid-frame timestamp until finalizeLevelRendering TAIL guarantees every
    // pass in the frame observes the identical nearClipPlane.

    private static boolean speedSyncDisabled;
    private static boolean speedSyncReady;
    private static boolean speedSyncLoggedActive;
    private static Object dhClientApiInstance;
    private static java.lang.reflect.Field dhMsSinceLastSpeedCheckField;
    private static java.lang.reflect.Field dhLastCamPosField;
    private static java.lang.reflect.Field dhCamSpeedAvgField;
    private static java.lang.reflect.Field dhMcRenderField;
    private static java.lang.reflect.Method dhRollingAvgAddMethod;
    private static java.lang.reflect.Method dhGetCamExactPosMethod;
    private static java.lang.reflect.Field dhImmersivePortalsField;
    private static java.lang.reflect.Method dhIsRenderingPortalMethod;
    private static Class<?> dhVec3dClass;
    private static java.lang.reflect.Field dhVec3dXField;
    private static java.lang.reflect.Field dhVec3dYField;
    private static java.lang.reflect.Field dhVec3dZField;
    private static long hbmLastSpeedCheckMs;
    private static boolean dhSpeedFrozenForFrame;

    private static boolean ensureSpeedSyncHandles() {
        if (speedSyncReady) return true;
        if (speedSyncDisabled) return false;
        try {
            Class<?> clientApiCls = Class.forName("com.seibel.distanthorizons.core.api.internal.ClientApi");
            Object instance = clientApiCls.getField("INSTANCE").get(null);
            java.lang.reflect.Field msField = clientApiCls.getDeclaredField("msSinceLastSpeedCheck");
            java.lang.reflect.Field lastPosField = clientApiCls.getDeclaredField("lastCameraPosForSpeedCheck");
            java.lang.reflect.Field speedAvgField = clientApiCls.getDeclaredField("cameraSpeedRollingAverage");
            java.lang.reflect.Field mcRenderField = clientApiCls.getDeclaredField("MC_RENDER");
            msField.setAccessible(true);
            lastPosField.setAccessible(true);
            speedAvgField.setAccessible(true);
            mcRenderField.setAccessible(true);

            // Defer (without permanently disabling) if DH singletons are not wired yet.
            if (instance == null || mcRenderField.get(null) == null || speedAvgField.get(instance) == null) {
                return false;
            }

            java.lang.reflect.Method addMethod = speedAvgField.getType().getMethod("add", double.class);
            addMethod.setAccessible(true);
            java.lang.reflect.Method camPosMethod = mcRenderField.getType().getMethod("getCameraExactPosition");
            camPosMethod.setAccessible(true);

            java.lang.reflect.Field ipField = null;
            java.lang.reflect.Method ipMethod = null;
            try {
                Class<?> delayedCls = Class.forName(
                        "com.seibel.distanthorizons.core.api.internal.ClientApi$DelayedAccessors");
                ipField = delayedCls.getDeclaredField("IMMERSIVE_PORTALS");
                ipField.setAccessible(true);
                ipMethod = ipField.getType().getMethod("isRenderingPortal");
                ipMethod.setAccessible(true);
            } catch (Throwable ignored) {}

            dhClientApiInstance = instance;
            dhMsSinceLastSpeedCheckField = msField;
            dhLastCamPosField = lastPosField;
            dhCamSpeedAvgField = speedAvgField;
            dhMcRenderField = mcRenderField;
            dhRollingAvgAddMethod = addMethod;
            dhGetCamExactPosMethod = camPosMethod;
            dhImmersivePortalsField = ipField;
            dhIsRenderingPortalMethod = ipMethod;
            speedSyncReady = true;
            return true;
        } catch (ClassNotFoundException | NoSuchFieldException | NoSuchMethodException e) {
            // Older or future DH build without this internal speed-check layout: silent no-op.
            speedSyncDisabled = true;
            MainRegistry.LOGGER.debug("HBM DH pre-frame speed sync unavailable on this DH build: {}", e.toString());
            return false;
        } catch (Throwable t) {
            MainRegistry.LOGGER.debug("HBM DH pre-frame speed sync deferred: {}", t.toString());
            return false;
        }
    }

    /**
     * Called at {@code IrisRenderingPipeline.beginLevelRendering} HEAD so DH's 50 ms
     * rolling camera speed updates before Iris caches {@code dhProjection}/{@code dhNearPlane},
     * then freezes DH's mid-frame check until {@link #restoreSpeedCheckAfterIrisFrame()}.
     */
    public static void syncSpeedBeforeIrisUniforms() {
        if (speedSyncDisabled || !ensureSpeedSyncHandles()) return;
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.level == null || mc.gameRenderer == null || mc.gameRenderer.getMainCamera() == null) {
                return;
            }
            if (dhImmersivePortalsField != null && dhIsRenderingPortalMethod != null) {
                Object ip = dhImmersivePortalsField.get(null);
                if (ip != null && Boolean.TRUE.equals(dhIsRenderingPortalMethod.invoke(ip))) {
                    return;
                }
            }
            Object mcRender = dhMcRenderField.get(null);
            if (mcRender == null) return;
            Object camPos = dhGetCamExactPosMethod.invoke(mcRender);
            if (camPos == null) return;

            Class<?> vecCls = camPos.getClass();
            if (dhVec3dClass != vecCls) {
                dhVec3dXField = vecCls.getField("x");
                dhVec3dYField = vecCls.getField("y");
                dhVec3dZField = vecCls.getField("z");
                dhVec3dXField.setAccessible(true);
                dhVec3dYField.setAccessible(true);
                dhVec3dZField.setAccessible(true);
                dhVec3dClass = vecCls;
            }

            long now = System.currentTimeMillis();
            long dhMs = dhMsSinceLastSpeedCheckField.getLong(dhClientApiInstance);

            // Inherit DH's real timestamp whenever shaders were toggled on or after normal frames.
            if (!dhSpeedFrozenForFrame && dhMs > hbmLastSpeedCheckMs && dhMs <= now) {
                hbmLastSpeedCheckMs = dhMs;
            }

            if (hbmLastSpeedCheckMs == 0L) {
                // First frame before DH ever ran its speed check: seed position without spiking.
                dhLastCamPosField.set(dhClientApiInstance, camPos);
                hbmLastSpeedCheckMs = now;
            } else if (hbmLastSpeedCheckMs + 50L < now) {
                double dtSec = (double) (now - hbmLastSpeedCheckMs) / 1000.0D;
                Object lastPos = dhLastCamPosField.get(dhClientApiInstance);
                if (lastPos != null && dtSec > 1.0E-4D) {
                    double dx = dhVec3dXField.getDouble(camPos) - dhVec3dXField.getDouble(lastPos);
                    double dy = dhVec3dYField.getDouble(camPos) - dhVec3dYField.getDouble(lastPos);
                    double dz = dhVec3dZField.getDouble(camPos) - dhVec3dZField.getDouble(lastPos);
                    double speed = Math.sqrt(dx * dx + dy * dy + dz * dz) / dtSec;
                    if (Double.isFinite(speed)) {
                        Object rollingAvg = dhCamSpeedAvgField.get(dhClientApiInstance);
                        if (rollingAvg != null) {
                            dhRollingAvgAddMethod.invoke(rollingAvg, speed);
                        }
                    }
                }
                dhLastCamPosField.set(dhClientApiInstance, camPos);
                hbmLastSpeedCheckMs = now;
            }

            // Prevent ClientApi.renderLodLayer(false) from mutating cameraSpeedRollingAverage
            // mid-frame (even across a transient stall up to 500 ms).
            dhMsSinceLastSpeedCheckField.setLong(dhClientApiInstance, now + 500L);
            dhSpeedFrozenForFrame = true;

            if (!speedSyncLoggedActive) {
                speedSyncLoggedActive = true;
                MainRegistry.LOGGER.info(
                        "HBM: DH/Iris pre-frame camera speed sync active (prevents mid-frame nearClipPlane desync)");
            }
        } catch (Throwable t) {
            if (dhSpeedFrozenForFrame) {
                restoreSpeedCheckAfterIrisFrame();
            }
            speedSyncDisabled = true;
            MainRegistry.LOGGER.debug("HBM DH pre-frame speed sync disabled after error: {}", t.toString());
        }
    }

    /**
     * Restores DH's {@code msSinceLastSpeedCheck} at {@code finalizeLevelRendering} TAIL so
     * DH resumes its native cadence immediately if shaders are unloaded.
     */
    public static void restoreSpeedCheckAfterIrisFrame() {
        if (!dhSpeedFrozenForFrame) return;
        dhSpeedFrozenForFrame = false;
        if (!speedSyncReady || dhClientApiInstance == null || dhMsSinceLastSpeedCheckField == null) return;
        try {
            dhMsSinceLastSpeedCheckField.setLong(dhClientApiInstance, hbmLastSpeedCheckMs);
        } catch (Throwable ignored) {}
    }
}

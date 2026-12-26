package com.hbm_m.client.compat.voxy;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.hbm_m.compat.voxy.VoxyCompat;
import com.hbm_m.main.MainRegistry;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * Reflection-only frame-state reader for Voxy (zero compile-time dependency).
 *
 * <p>Supports both Voxy {@code 1db539c0+} ({@code IVoxyRenderSystemHolder.getNullable()})
 * and older 1.21.1 forks / runtime bridges ({@code IGetVoxyRenderSystem.getVoxyRenderSystem()}
 * on {@code LevelRenderer}). Extracts the active {@code GL_DEPTH24_STENCIL8} texture ID
 * ({@code fbTranslucent} under Iris when valid, else {@code fb}), viewport projection,
 * clip planes, and {@code RenderProperties} ({@code isReverseZ}, {@code isZero2One}).</p>
 */
@OnlyIn(Dist.CLIENT)
public final class VoxyClientState {

    private static final Matrix4f scratchInvProj = new Matrix4f();
    private static final Vector4f depthRow = new Vector4f();

    private static int depthTextureId = -1;
    private static float nearPlane = 0.05F;
    private static float farPlane = 48000.0F;
    private static boolean reverseZ = false;
    private static boolean zeroToOne = false;
    private static boolean active = false;

    private static boolean handlesInitialized = false;
    private static boolean failedPermanently = false;
    private static boolean loggedActiveOnce = false;
    private static long lastCheckedRenderFrame = Long.MIN_VALUE;
    private static boolean lastCheckedActive = false;

    // VoxyRenderSystem lookup
    private static Method holderGetNullable;
    private static Method legacyGetRenderSystem;

    // VoxyRenderSystem members
    private static Class<?> cachedRsClass;
    private static Method rsGetViewport;
    private static Field rsViewportField;
    private static Field rsPipelineField;

    // Viewport members
    private static Class<?> cachedVpClass;
    private static Field vpProjectionField;
    private static Field vpNearField;
    private static Field vpFarField;
    private static Field vpPropertiesField;

    // RenderProperties members
    private static Class<?> cachedPropsClass;
    private static Method propsIsReverseZ;
    private static Method propsIsZero2One;

    // Pipeline / DepthFramebuffer / GlTexture members
    private static Class<?> cachedPipelineClass;
    private static Field pipeFbField;
    private static Field pipeFbTranslucentField;
    private static Class<?> cachedFbClass;
    private static Method fbGetDepthTex;
    private static Class<?> cachedTexClass;
    private static Field texIdField;

    private VoxyClientState() {}

    public static boolean refreshAndCheckActive() {
        long currentFrame = com.hbm_m.client.render.IrisShadowBatchCollector.renderFrame();
        if (currentFrame > 0 && currentFrame == lastCheckedRenderFrame) {
            return lastCheckedActive;
        }
        lastCheckedRenderFrame = currentFrame;
        lastCheckedActive = false;
        active = false;
        depthTextureId = -1;
        depthRow.zero();

        if (failedPermanently || !VoxyCompat.isModPresent()) {
            return false;
        }
        try {
            initHandlesOnce();
            Object rs = resolveRenderSystem();
            if (rs == null) {
                return false;
            }
            Object vp = resolveViewport(rs);
            if (vp == null) {
                return false;
            }
            Object pipe = resolvePipeline(rs);
            if (pipe == null) {
                return false;
            }

            int texId = resolveDepthTextureId(pipe);
            if (texId <= 0) {
                return false;
            }

            resolveViewportFields(vp);
            if (vpProjectionField == null || !(vpProjectionField.get(vp) instanceof Matrix4f proj)) {
                return false;
            }
            float near = vpNearField != null ? vpNearField.getFloat(vp) : 0.05F;
            float far = vpFarField != null ? vpFarField.getFloat(vp) : 48000.0F;
            if (!(near > 0.0F) || !(far > near)) {
                return false;
            }

            boolean revZ = false;
            boolean z2o = false;
            if (vpPropertiesField != null) {
                Object props = vpPropertiesField.get(vp);
                if (props != null) {
                    resolvePropsMethods(props.getClass());
                    if (propsIsReverseZ != null) {
                        revZ = (Boolean) propsIsReverseZ.invoke(props);
                    }
                    if (propsIsZero2One != null) {
                        z2o = (Boolean) propsIsZero2One.invoke(props);
                    }
                }
            }

            scratchInvProj.set(proj).invert().getRow(3, depthRow);
            if (!depthRow.isFinite()) {
                depthRow.zero();
                return false;
            }

            depthTextureId = texId;
            nearPlane = near;
            farPlane = far;
            reverseZ = revZ;
            zeroToOne = z2o;
            active = true;
            lastCheckedActive = true;

            if (!loggedActiveOnce) {
                loggedActiveOnce = true;
                MainRegistry.LOGGER.info(
                        "HBM: Voxy backend active (depthTex={}, near={}, far={}, reverseZ={}, zeroToOne={})",
                        depthTextureId, nearPlane, farPlane, reverseZ, zeroToOne);
            }
            return true;
        } catch (LinkageError | NoSuchFieldException | NoSuchMethodException t) {
            failedPermanently = true;
            MainRegistry.LOGGER.warn("HBM: Voxy reflection incompatible, disabling Voxy backend:", t);
            return false;
        } catch (Throwable t) {
            // Transient error (e.g. mid-reload pipeline swap): skip this frame without latching permanently
            MainRegistry.LOGGER.debug("HBM: Voxy state read skipped this frame: {}", t.toString());
            return false;
        }
    }

    private static void initHandlesOnce() {
        if (handlesInitialized) return;
        handlesInitialized = true;
        try {
            Class<?> holderCls = Class.forName("me.cortex.voxy.client.core.IVoxyRenderSystemHolder");
            holderGetNullable = holderCls.getMethod("getNullable");
        } catch (Throwable ignored) {}
        if (holderGetNullable == null) {
            try {
                Class<?> legacyCls = Class.forName("me.cortex.voxy.client.core.IGetVoxyRenderSystem");
                legacyGetRenderSystem = legacyCls.getMethod("getVoxyRenderSystem");
            } catch (Throwable ignored) {}
        }
    }

    private static Object resolveRenderSystem() throws Exception {
        Object lr = Minecraft.getInstance().levelRenderer;
        if (lr == null) return null;
        if (holderGetNullable != null) {
            if (holderGetNullable.getDeclaringClass().isInstance(lr)) {
                return holderGetNullable.invoke(null);
            }
            return null;
        }
        if (legacyGetRenderSystem != null && legacyGetRenderSystem.getDeclaringClass().isInstance(lr)) {
            return legacyGetRenderSystem.invoke(lr);
        }
        return null;
    }

    private static Object resolveViewport(Object rs) throws Exception {
        Class<?> cls = rs.getClass();
        if (cls != cachedRsClass) {
            cachedRsClass = cls;
            rsGetViewport = findMethod(cls, "getViewport");
            rsViewportField = findField(cls, "viewport");
            rsPipelineField = findField(cls, "pipeline");
        }
        if (rsGetViewport != null) {
            return rsGetViewport.invoke(rs);
        }
        if (rsViewportField != null) {
            return rsViewportField.get(rs);
        }
        return null;
    }

    private static Object resolvePipeline(Object rs) throws Exception {
        if (rsPipelineField != null) {
            return rsPipelineField.get(rs);
        }
        return null;
    }

    private static void resolveViewportFields(Object vp) {
        Class<?> cls = vp.getClass();
        if (cls != cachedVpClass) {
            cachedVpClass = cls;
            vpProjectionField = findField(cls, "projection");
            vpNearField = findField(cls, "nearPlane");
            vpFarField = findField(cls, "farPlane");
            vpPropertiesField = findField(cls, "properties");
        }
    }

    private static void resolvePropsMethods(Class<?> cls) {
        if (cls != cachedPropsClass) {
            cachedPropsClass = cls;
            propsIsReverseZ = findMethod(cls, "isReverseZ");
            propsIsZero2One = findMethod(cls, "isZero2One");
        }
    }

    private static int resolveDepthTextureId(Object pipe) throws Exception {
        Class<?> cls = pipe.getClass();
        if (cls != cachedPipelineClass) {
            cachedPipelineClass = cls;
            pipeFbTranslucentField = findField(cls, "fbTranslucent");
            pipeFbField = findField(cls, "fb");
        }
        // Prefer fbTranslucent on IrisVoxyRenderPipeline if allocated, else fb
        if (pipeFbTranslucentField != null) {
            int transId = extractDepthTexId(pipeFbTranslucentField.get(pipe));
            if (transId > 0) {
                return transId;
            }
        }
        if (pipeFbField != null) {
            return extractDepthTexId(pipeFbField.get(pipe));
        }
        return -1;
    }

    private static int extractDepthTexId(Object depthFb) throws Exception {
        if (depthFb == null) return -1;
        Class<?> fbCls = depthFb.getClass();
        if (fbCls != cachedFbClass) {
            cachedFbClass = fbCls;
            fbGetDepthTex = findMethod(fbCls, "getDepthTex");
        }
        if (fbGetDepthTex == null) return -1;
        Object glTex = fbGetDepthTex.invoke(depthFb);
        if (glTex == null) return -1;
        Class<?> texCls = glTex.getClass();
        if (texCls != cachedTexClass) {
            cachedTexClass = texCls;
            texIdField = findField(texCls, "id");
        }
        return texIdField != null ? texIdField.getInt(glTex) : -1;
    }

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {}
        }
        return null;
    }

    public static boolean isActive() { return active; }
    public static int depthTextureId() { return depthTextureId; }
    public static Vector4fc depthRow() { return depthRow; }
    public static float nearPlane() { return nearPlane; }
    public static float farPlane() { return farPlane; }
    public static boolean reverseZ() { return reverseZ; }
    public static boolean zeroToOne() { return zeroToOne; }
}

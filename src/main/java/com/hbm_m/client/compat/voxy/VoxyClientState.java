package com.hbm_m.client.compat.voxy;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import com.hbm_m.compat.voxy.VoxyCompat;
import com.hbm_m.main.MainRegistry;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.opengl.GL11;

/**
 * Reflection-only frame-state reader for Voxy (zero compile-time dependency).
 *
 * <p>Uses multi-version signature lookup with structural type-based fallbacks so it
 * survives Voxy refactors and Roxy runtime-bridged builds across MC versions:</p>
 * <ul>
 *   <li>{@code VoxyRenderSystem} resolution: tries static {@code getNullable()} on
 *       {@code IGetVoxyRenderSystem} / {@code IVoxyRenderSystemHolder}, instance methods
 *       {@code voxy$getRenderSystem()} / {@code getVoxyRenderSystem()} on {@code LevelRenderer},
 *       and finally scans {@code LevelRenderer}'s methods/fields by return/field type
 *       ({@code *VoxyRenderSystem}).</li>
 *   <li>{@code Viewport} / {@code AbstractRenderPipeline} / {@code DepthFramebuffer} /
 *       {@code GlTexture} / {@code RenderProperties}: tries known field/method names first,
 *       then falls back to structural type matching.</li>
 *   <li>Validates GL texture handle ({@code glIsTexture}), projection finiteness, and
 *       clip-plane sanity every frame; never latches permanently on transient nulls.</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class VoxyClientState {

    private static final float DEFAULT_NEAR = 0.05F;
    private static final float DEFAULT_FAR = 48000.0F;

    private static final Matrix4f scratchInvProj = new Matrix4f();
    private static final Vector4f depthRow = new Vector4f();

    private static int depthTextureId = -1;
    private static float nearPlane = DEFAULT_NEAR;
    private static float farPlane = DEFAULT_FAR;
    private static boolean reverseZ = false;
    private static boolean zeroToOne = false;
    private static boolean active = false;

    private static boolean handlesInitialized = false;
    private static boolean failedPermanently = false;
    private static boolean loggedActiveOnce = false;
    private static boolean loggedResolveMissOnce = false;
    private static long lastCheckedRenderFrame = Long.MIN_VALUE;
    private static boolean lastCheckedActive = false;

    // VoxyRenderSystem lookup (resolved in priority order)
    private static Method staticGetNullable;
    private static Class<?> cachedLrClass;
    private static Method lrGetRenderSystem;
    private static Field lrRenderSystemField;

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
    private static Field propsReverseZField;
    private static Field propsZero2OneField;

    // Pipeline / DepthFramebuffer / GlTexture members
    private static Class<?> cachedPipelineClass;
    private static Field pipeFbTranslucentField;
    private static Field pipeFbField;
    private static Class<?> cachedFbClass;
    private static Method fbGetDepthTex;
    private static Field fbDepthBufferField;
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
                // Normal during Iris shadow pass or before first Voxy frame
                return false;
            }
            Object pipe = resolvePipeline(rs);
            if (pipe == null) {
                return false;
            }

            int texId = resolveDepthTextureId(pipe);
            if (texId <= 0 || !GL11.glIsTexture(texId)) {
                return false;
            }

            resolveViewportFields(vp);
            if (vpProjectionField == null || !(vpProjectionField.get(vp) instanceof Matrix4f proj)) {
                return false;
            }
            float near = (vpNearField != null) ? vpNearField.getFloat(vp) : DEFAULT_NEAR;
            float far = (vpFarField != null) ? vpFarField.getFloat(vp) : DEFAULT_FAR;
            if (!Float.isFinite(near) || near <= 0.0F) near = DEFAULT_NEAR;
            if (!Float.isFinite(far) || far <= near) far = DEFAULT_FAR;

            boolean revZ = false;
            boolean z2o = false;
            if (vpPropertiesField != null) {
                Object props = vpPropertiesField.get(vp);
                if (props != null) {
                    resolvePropsAccessors(props.getClass());
                    if (propsIsReverseZ != null) {
                        revZ = (Boolean) propsIsReverseZ.invoke(props);
                    } else if (propsReverseZField != null) {
                        revZ = propsReverseZField.getBoolean(props);
                    }
                    if (propsIsZero2One != null) {
                        z2o = (Boolean) propsIsZero2One.invoke(props);
                    } else if (propsZero2OneField != null) {
                        z2o = propsZero2OneField.getBoolean(props);
                    }
                }
            }

            scratchInvProj.set(proj).invert().getRow(3, depthRow);
            if (!depthRow.isFinite() || (depthRow.x == 0.0F && depthRow.y == 0.0F && depthRow.z == 0.0F && depthRow.w == 0.0F)) {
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
                        "HBM: Voxy backend active (rs={}, pipe={}, depthTex={}, near={}, far={}, reverseZ={}, zeroToOne={})",
                        rs.getClass().getSimpleName(), pipe.getClass().getSimpleName(),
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
        // Try static getNullable() on known Voxy holder interfaces (0.2.16+ and newer forks)
        String[] holderClasses = {
                "me.cortex.voxy.client.core.IGetVoxyRenderSystem",
                "me.cortex.voxy.client.core.IVoxyRenderSystemHolder"
        };
        for (String clsName : holderClasses) {
            try {
                Class<?> cls = Class.forName(clsName);
                Method m = cls.getMethod("getNullable");
                if (Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 0) {
                    m.setAccessible(true);
                    staticGetNullable = m;
                    return;
                }
            } catch (Throwable ignored) {}
        }
    }

    private static Object resolveRenderSystem() throws Exception {
        if (staticGetNullable != null) {
            try {
                Object rs = staticGetNullable.invoke(null);
                if (rs != null) {
                    return rs;
                }
            } catch (Throwable ignored) {
                // Fall through to LevelRenderer inspection if static helper fails
                staticGetNullable = null;
            }
        }
        Object lr = Minecraft.getInstance().levelRenderer;
        if (lr == null) return null;

        Class<?> lrCls = lr.getClass();
        if (lrCls != cachedLrClass) {
            cachedLrClass = lrCls;
            lrGetRenderSystem = resolveLrRenderSystemMethod(lrCls);
            lrRenderSystemField = (lrGetRenderSystem == null) ? resolveLrRenderSystemField(lrCls) : null;
            if (lrGetRenderSystem == null && lrRenderSystemField == null && !loggedResolveMissOnce) {
                loggedResolveMissOnce = true;
                MainRegistry.LOGGER.warn("HBM: Voxy detected, but could not locate VoxyRenderSystem accessor on {}", lrCls.getName());
            }
        }
        if (lrGetRenderSystem != null) {
            return lrGetRenderSystem.invoke(lr);
        }
        if (lrRenderSystemField != null) {
            return lrRenderSystemField.get(lr);
        }
        return null;
    }

    private static Method resolveLrRenderSystemMethod(Class<?> lrCls) {
        String[] names = { "voxy$getRenderSystem", "getVoxyRenderSystem" };
        for (String name : names) {
            Method m = findMethod(lrCls, name);
            if (m != null) return m;
        }
        // Structural fallback: any 0-arg method whose return type is *VoxyRenderSystem
        for (Class<?> c = lrCls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && !Modifier.isStatic(m.getModifiers())
                        && m.getReturnType().getName().endsWith("VoxyRenderSystem")) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        for (Method m : lrCls.getMethods()) {
            if (m.getParameterCount() == 0 && !Modifier.isStatic(m.getModifiers())
                    && m.getReturnType().getName().endsWith("VoxyRenderSystem")) {
                m.setAccessible(true);
                return m;
            }
        }
        return null;
    }

    private static Field resolveLrRenderSystemField(Class<?> lrCls) {
        for (Class<?> c = lrCls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers())
                        && f.getType().getName().endsWith("VoxyRenderSystem")) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        return null;
    }

    private static Object resolveViewport(Object rs) throws Exception {
        Class<?> cls = rs.getClass();
        if (cls != cachedRsClass) {
            cachedRsClass = cls;
            rsGetViewport = findMethod(cls, "getViewport");
            if (rsGetViewport == null) {
                rsGetViewport = findZeroArgMethodByReturnTypeSuffix(cls, "Viewport");
            }
            rsViewportField = findField(cls, "viewport");
            if (rsViewportField == null) {
                rsViewportField = findFieldByTypeSuffix(cls, "Viewport");
            }
            rsPipelineField = findField(cls, "pipeline");
            if (rsPipelineField == null) {
                rsPipelineField = findFieldByTypeSuffix(cls, "RenderPipeline");
            }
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
            if (vpProjectionField == null) {
                // Structural fallback: pick a Matrix4f field containing "proj" (excluding "vanilla")
                for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                    for (Field f : c.getDeclaredFields()) {
                        if (Matrix4f.class.isAssignableFrom(f.getType())) {
                            String lower = f.getName().toLowerCase();
                            if (lower.contains("proj") && !lower.contains("vanilla")) {
                                f.setAccessible(true);
                                vpProjectionField = f;
                                break;
                            }
                        }
                    }
                    if (vpProjectionField != null) break;
                }
            }
            vpNearField = findField(cls, "nearPlane");
            vpFarField = findField(cls, "farPlane");
            vpPropertiesField = findField(cls, "properties");
            if (vpPropertiesField == null) {
                vpPropertiesField = findFieldByTypeSuffix(cls, "RenderProperties");
            }
        }
    }

    private static void resolvePropsAccessors(Class<?> cls) {
        if (cls != cachedPropsClass) {
            cachedPropsClass = cls;
            propsIsReverseZ = findMethod(cls, "isReverseZ");
            propsIsZero2One = findMethod(cls, "isZero2One");
            propsReverseZField = (propsIsReverseZ == null) ? findField(cls, "isReverseZ") : null;
            propsZero2OneField = (propsIsZero2One == null) ? findField(cls, "isZero2One") : null;
        }
    }

    private static int resolveDepthTextureId(Object pipe) throws Exception {
        Class<?> cls = pipe.getClass();
        if (cls != cachedPipelineClass) {
            cachedPipelineClass = cls;
            pipeFbTranslucentField = findField(cls, "fbTranslucent");
            pipeFbField = findField(cls, "fb");
            if (pipeFbField == null) {
                pipeFbField = findFieldByTypeSuffix(cls, "DepthFramebuffer");
            }
        }
        // Prefer fbTranslucent on IrisVoxyRenderPipeline if allocated and valid, else fb
        if (pipeFbTranslucentField != null) {
            int transId = extractDepthTexId(pipeFbTranslucentField.get(pipe));
            if (transId > 0 && GL11.glIsTexture(transId)) {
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
            if (fbGetDepthTex == null) {
                fbGetDepthTex = findZeroArgMethodByReturnTypeSuffix(fbCls, "GlTexture");
            }
            fbDepthBufferField = findField(fbCls, "depthBuffer");
            if (fbDepthBufferField == null) {
                fbDepthBufferField = findFieldByTypeSuffix(fbCls, "GlTexture");
            }
        }
        Object glTex = null;
        if (fbGetDepthTex != null) {
            glTex = fbGetDepthTex.invoke(depthFb);
        } else if (fbDepthBufferField != null) {
            glTex = fbDepthBufferField.get(depthFb);
        }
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

    private static Field findFieldByTypeSuffix(Class<?> cls, String suffix) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType().getName().endsWith(suffix)) {
                    f.setAccessible(true);
                    return f;
                }
            }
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
        try {
            Method m = cls.getMethod(name);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException ignored) {}
        return null;
    }

    private static Method findZeroArgMethodByReturnTypeSuffix(Class<?> cls, String suffix) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && !Modifier.isStatic(m.getModifiers())
                        && m.getReturnType().getName().endsWith(suffix)) {
                    m.setAccessible(true);
                    return m;
                }
            }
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

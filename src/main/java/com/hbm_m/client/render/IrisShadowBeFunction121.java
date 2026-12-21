package com.hbm_m.client.render;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.hbm_m.main.MainRegistry;

import net.minecraft.client.renderer.RenderBuffers;

/**
 * Shadow-pass block-entity dispatch bridge for Minecraft 1.21.1 (Iris + Sodium).
 * <p>
 * <b>Contract:</b> On the first shadow pass ({@link #onShadowPassStart()}),
 * reflectively installs a {@code Proxy} for Iris's
 * {@code ShadowRenderingState.BlockEntityRenderFunction} that chains the default
 * {@code ShadowRenderer::renderBlockEntities} call and then dispatches live Nucleus
 * machines via {@link NucleusDispatcherBypass#renderShadowBlockEntities}, preserving
 * the in-place shadow {@code PoseStack} contract.
 * <p>
 * <b>Thread safety &amp; version guard:</b> Render-thread only; inert without Iris or
 * active Nucleus machines, and compiled to a no-op below 1.21.1 (Oculus 1.20.1 owns
 * its own shadow BE dispatch). Uses reflection only (no compile-time Iris types).
 * <p>
 * See {@code docs/postmortems/oculus-compat-and-shader-compile.md} for why Iris 1.21.1
 * + Sodium skips vanilla block-entity shadow dispatch without this bridge.
 */
public final class IrisShadowBeFunction121 {

    private static final String STATE_CLASS = "net.irisshaders.iris.shadows.ShadowRenderingState";
    private static final String FUNCTION_IFACE = "net.irisshaders.iris.shadows.ShadowRenderingState$BlockEntityRenderFunction";
    private static final String SHADOW_RENDERER_CLASS = "net.irisshaders.iris.shadows.ShadowRenderer";

    /** Set once the proxy is installed; never uninstalled (Iris never resets the field). */
    private static boolean installed = false;

    /** {@code ShadowRenderer.renderBlockEntities(RenderBuffers, PoseStack, Camera, d, d, d, float, boolean, boolean)} */
    private static Method vanillaRenderBlockEntities;

    private IrisShadowBeFunction121() {}

    /**
     * Called from {@code MixinIrisShadowRenderer} at {@code renderShadows} HEAD
     * (both versions; no-ops everywhere but 1.21.1 and only before first install).
     */
    public static void onShadowPassStart() {
        //? if >= 1.21.1 {
        /*if (installed) {
            return;
        }
        try {
            Class<?> stateClass = Class.forName(STATE_CLASS);
            Class<?> functionClass = Class.forName(FUNCTION_IFACE);

            // Resolve the previous/default function: the field's initializer value,
            // ShadowRenderer::renderBlockEntities (public, ShadowRenderer.java:591).
            Class<?> shadowRendererClass = Class.forName(SHADOW_RENDERER_CLASS);
            vanillaRenderBlockEntities = shadowRendererClass.getMethod("renderBlockEntities",
                    RenderBuffers.class, PoseStack.class, net.minecraft.client.Camera.class,
                    double.class, double.class, double.class,
                    float.class, boolean.class, boolean.class);

            Object proxy = Proxy.newProxyInstance(functionClass.getClassLoader(),
                    new Class<?>[] {functionClass}, IrisShadowBeFunction121::dispatch);

            stateClass.getMethod("setBlockEntityRenderFunction", functionClass)
                    .invoke(null, proxy);
            installed = true;
            MainRegistry.LOGGER.info(
                    "[HBM-M] Installed Iris 1.21.1 shadow BlockEntityRenderFunction "
                            + "(no default install point exists on this version; vanilla list "
                            + "behavior chained through ShadowRenderer::renderBlockEntities)");
        } catch (Throwable t) {
            // Fail soft: without the function machines simply cast no shadows
            // (the pre-existing 1.21.1 behavior); retry on the next shadow pass.
            vanillaRenderBlockEntities = null;
            MainRegistry.LOGGER.warn(
                    "[HBM-M] Could not install Iris 1.21.1 shadow BE function - "
                            + "machines will not cast Iris shadows", t);
        }
        *///?}
    }

    /**
     * InvocationHandler for the proxy: kept as a method reference
     * ({@code (proxy, method, args) -> ...}) so the interface types stay
     * reflective and the file compiles without Iris on the classpath.
     * Signature (Iris 1.21.1, ShadowRenderingState.java:26-28):
     * {@code int renderBlockEntities(ShadowRenderer, RenderBuffers, PoseStack,
     * Camera, double cameraX, cameraY, cameraZ, float tickDelta,
     * boolean hasEntityFrustum, boolean lightsOnly)}.
     */
    private static Object dispatch(Object proxy, Method method, Object[] args) throws Throwable {
        // args: 0=ShadowRenderer, 1=RenderBuffers, 2=PoseStack, 3=Camera,
        //       4/5/6=cameraX/Y/Z, 7=tickDelta, 8=hasEntityFrustum, 9=lightsOnly
        RenderBuffers buffers = (RenderBuffers) args[1];
        PoseStack modelView = (PoseStack) args[2];
        double camX = (Double) args[4];
        double camY = (Double) args[5];
        double camZ = (Double) args[6];
        float tickDelta = (Float) args[7];
        boolean hasEntityFrustum = (Boolean) args[8];
        boolean lightsOnly = (Boolean) args[9];

        // 1) Vanilla list behavior, exactly as before we replaced the field
        //    (the initializer reference is public and stateless beyond args).
        int vanilla = (Integer) vanillaRenderBlockEntities.invoke(args[0],
                buffers, modelView, args[3],
                camX, camY, camZ, tickDelta, hasEntityFrustum, lightsOnly);

        // 2) Our live machines, same loop contract as ShadowRenderer's own loop:
        //    the passed stack IS the shadow modelView, mutated per-BE via
        //    push/translate/render/pop (never cleared).
        int ours = NucleusDispatcherBypass.renderShadowBlockEntities(modelView,
                buffers.bufferSource(), camX, camY, camZ, tickDelta,
                hasEntityFrustum, lightsOnly);

        return vanilla + ours;
    }

    /** For diagnostics: whether the 1.21.1 shadow BE function is installed. */
    public static boolean isInstalled() {
        return installed;
    }
}

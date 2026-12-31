package com.hbm_m.client.render.shader;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLCapabilities;

/**
 * OpenGL 3.2 Core-safe wrapper for Sampler Objects ({@code GL_ARB_sampler_objects} / GL 3.3).
 *
 * <p>Minecraft 1.20.1/1.21.1's minimum profile is OpenGL 3.2 Core. Calling
 * {@code GL33.glGenSamplers} / {@code glBindSampler} or querying {@code GL_SAMPLER_BINDING}
 * on a pure GL 3.2 context without {@code GL_ARB_sampler_objects} emits {@code GL_INVALID_ENUM}
 * or throws an LWJGL missing-capability error. All screen-space passes route through this
 * helper so GL 3.3+ contexts get a shared {@code GL_NEAREST + GL_CLAMP_TO_EDGE} sampler
 * (overriding foreign mipmap/compare sampler state), while pure GL 3.2 contexts degrade
 * cleanly to texture-object parameters without errors.</p>
 */
public final class GlSamplerCompat {

    private static int sharedNearestClamp = -1;

    private GlSamplerCompat() {}

    /** True when OpenGL 3.3+ or {@code GL_ARB_sampler_objects} is available on the current context. */
    public static boolean isSupported() {
        try {
            GLCapabilities caps = GL.getCapabilities();
            return caps != null && (caps.OpenGL33 || caps.GL_ARB_sampler_objects);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Returns the sampler bound to the currently active texture unit, or {@code 0} on GL 3.2. */
    public static int getBindingForActiveUnit() {
        if (!isSupported()) return 0;
        return GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
    }

    /**
     * Returns the sampler bound to {@code unit} (0-based), or {@code 0} on GL 3.2.
     * Uses {@code glGetInteger(GL_SAMPLER_BINDING)} after selecting {@code GL_TEXTURE0 + unit}
     * because {@code GL_SAMPLER_BINDING} is NOT a spec-valid indexed query for {@code glGetIntegeri_v}
     * (strict Mesa/AMD/Intel/Apple drivers emit {@code GL_INVALID_ENUM}).
     */
    public static int getBinding(int unit) {
        if (!isSupported()) return 0;
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int target = GL13.GL_TEXTURE0 + unit;
        if (prevActive != target) {
            GlStateManager._activeTexture(target);
        }
        int binding = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        if (prevActive != target) {
            GlStateManager._activeTexture(prevActive);
        }
        return binding;
    }

    /** Binds {@code sampler} (or {@code 0} to unbind) on {@code unit} (0-based); no-op on GL 3.2. */
    public static void bind(int unit, int sampler) {
        if (!isSupported()) return;
        GL33.glBindSampler(unit, sampler);
    }

    /**
     * Returns a shared {@code GL_NEAREST} + {@code GL_CLAMP_TO_EDGE} sampler object
     * (default {@code GL_TEXTURE_COMPARE_MODE = GL_NONE}), or {@code 0} on GL 3.2.
     */
    public static int nearestClampSampler() {
        if (!isSupported()) return 0;
        if (sharedNearestClamp == -1 || !GL33.glIsSampler(sharedNearestClamp)) {
            sharedNearestClamp = GL33.glGenSamplers();
            GL33.glSamplerParameteri(sharedNearestClamp, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL33.glSamplerParameteri(sharedNearestClamp, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL33.glSamplerParameteri(sharedNearestClamp, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL33.glSamplerParameteri(sharedNearestClamp, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        return sharedNearestClamp;
    }

    /** Deletes the shared sampler object on context teardown / resource reload. */
    public static void destroy() {
        if (sharedNearestClamp != -1) {
            if (isSupported() && GL33.glIsSampler(sharedNearestClamp)) {
                GL33.glDeleteSamplers(sharedNearestClamp);
            }
            sharedNearestClamp = -1;
        }
    }
}

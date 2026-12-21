package com.hbm_m.client.render.shader;

import net.minecraft.client.renderer.ShaderInstance;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Forced resynchronization of the static program cache of a custom
 * {@link ShaderInstance} against the real GL state.
 *
 * <p>With the shader pack disabled, Oculus once per frame performs a raw
 * {@code GlStateManager._glUseProgram(0)} (VanillaRenderingPipeline
 * .beginLevelRendering) without updating the private static
 * {@code ShaderInstance.lastProgramId}. If the previous frame ended with our
 * shader, the next {@code apply()} sees programId == lastProgramId and SKIPS
 * the real bind - all glUniform/glDrawElements go to program 0 ("No active
 * program", black geometry with a garbage matrix), and the state sticks for
 * all subsequent frames.</p>
 *
 * <p>Fix without mixins: before drawing, compare GL_CURRENT_PROGRAM with the
 * shader id; on a mismatch, bind the shader's program directly (managed
 * {@code GlStateManager._glUseProgram}). Normally this is a single
 * glGetInteger per pass. {@code shader.clear()} is NOT usable here: it only
 * resets the vanilla {@code ShaderInstance} statics and binds program 0, while
 * {@code ExtendedShader.apply()} gates its bind on Iris's own static
 * {@code ExtendedShader.lastApplied}, which nothing but an actual bind can
 * satisfy.</p>
 *
 * <p>Call sites: {@code com.hbm_m.client.render.SingleMeshVboRenderer}
 * (rocket meshes, block_lit), the DH depth copy ({@code DhDepthCopy}), the
 * AFTER_WEATHER pass entries in {@code EngineHandler} (Torex clouds/flash),
 * the far-content depth copy in {@code EngineHandler} (via
 * {@code ShaderBindResync.tryApply}), {@code ShaderBindResync.tryApply},
 * {@code MdiBatchCoordinator} (MDI flush - compute passes clobber the program
 * between apply and the draws) and all three flush stages of
 * {@code VanillaInstancedBatchRenderer}.</p>
 */
public final class ShaderBindResync {

    private ShaderBindResync() {}

    /**
     * Set by code paths that bind GL programs directly via {@code glUseProgram}
     * (compute bake/cull/Hi-Z passes, scatter uploads). Consumed by the next
     * {@link #ensureFreshBind} to force a direct rebind even when numeric IDs
     * happen to match.
     *
     * <p>Invariant: numeric ID matching alone cannot detect deleted-and-recycled
     * GL program IDs across pipeline rebuilds (handled by the fingerprint probe
     * in {@link IrisExtendedShaderAccess}); this flag closes the window between
     * raw foreign binds and the next {@code apply()}.
     * See {@code docs/postmortems/oculus-compat-and-shader-compile.md}.</p>
     */
    private static volatile boolean foreignProgramSinceLastSync;

    /**
     * Marks that one of our raw {@code glUseProgram} calls broke the shader-apply
     * bind cache; the next {@link #ensureFreshBind} forces an honest rebind.
     * Cheap (one volatile store) - call it in the epilogue of any entry point
     * that ends with a foreign program bound.
     */
    public static void markForeignProgramBind() {
        foreignProgramSinceLastSync = true;
    }

    /**
     * Ensures the shader's next {@code apply()} uploads uniforms into its own
     * GL program. If {@code GL_CURRENT_PROGRAM} differs from {@code shader.getId()}
     * (or a foreign raw bind was marked), binds the shader directly via
     * {@code GlStateManager._glUseProgram}.
     *
     * <p>Invariant: {@code shader.clear()} only resets vanilla {@code ShaderInstance}
     * statics and binds program 0, leaving Iris's {@code ExtendedShader.lastApplied}
     * intact so a subsequent {@code apply()} skips rebinding.
     * See {@code docs/postmortems/oculus-compat-and-shader-compile.md}.</p>
     */
    public static void ensureFreshBind(ShaderInstance shader) {
        if (shader == null) {
            return;
        }
        boolean force = foreignProgramSinceLastSync;
        foreignProgramSinceLastSync = false;
        try {
            if (force || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != shader.getId()) {
                com.mojang.blaze3d.platform.GlStateManager._glUseProgram(shader.getId());
                if (GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != shader.getId()) {
                    // Safety fallback: GlStateManager._glUseProgram is normally a direct
                    // pass-through, so this only fires if a loader patch intercepts it.
                    GL20.glUseProgram(shader.getId());
                }
            } else {
                sampleSkipBind(shader);
            }
        } catch (Exception ignored) {
            // GL context unavailable/foreign patch - worst case equals old behavior
        }
    }

    private static volatile long lastSkipSampleMs;
    /** Shader ids whose numeric-match sample already ran at INFO this session. */
    private static final java.util.HashSet<Integer> SKIP_SAMPLES_LOGGED = new java.util.HashSet<>();

    /**
     * One sample per 5 s of the dangerous state this class exists for: the apply()
     * is about to SKIP its bind because the bound program id numerically equals
     * {@code shader.getId()}. With nvidia recycling deleted program names this is
     * also exactly the signature of a STALE shader object - its program destroyed
     * by a pipeline rebuild, the name now owned by a different live program; every
     * uniform push then fails with GL_INVALID_OPERATION while the rendering keeps
     * working (the real program's uniform state is untouched). The sample names
     * the shader so a stale cache is identifiable from the log alone.
     *
     * <p>The numeric-match path is also the HEALTHY steady state (bound program
     * genuinely is this shader's), so only the FIRST sample per shader id logs at
     * INFO - every 5 s repetition of a known id goes to DEBUG to keep a clean log
     * clean.</p>
     */
    private static void sampleSkipBind(ShaderInstance shader) {
        long now = System.currentTimeMillis();
        if (now - lastSkipSampleMs < 5000) {
            return;
        }
        lastSkipSampleMs = now;
        String name;
        int id;
        String cls;
        boolean live;
        long gen;
        try {
            name = shader.getName();
            id = shader.getId();
            cls = shader.getClass().getSimpleName();
            live = GL20.glIsProgram(id);
            gen = IrisExtendedShaderAccess.getPipelineGeneration();
        } catch (Exception t) {
            name = "<no name>";
            id = -1;
            cls = "<no class>";
            live = false;
            gen = -1L;
        }
        boolean first = id >= 0 && SKIP_SAMPLES_LOGGED.add(id);
        if (SKIP_SAMPLES_LOGGED.size() > 32) {
            SKIP_SAMPLES_LOGGED.clear();
        }
        String line = "[HBM-M] ShaderBindResync: skip-bind apply (numeric match): shader='{}' id={} ({}), "
                + "glIsProgram={}, pipelineGen={}. Healthy when the bound program really is this "
                + "shader's; if GL_INVALID_OPERATION uniform errors repeat in the same seconds, "
                + "this cached object is stale (program destroyed, name recycled to another program).";
        if (first) {
            MainRegistry_LOGGER.info(line, name, id, cls, live, gen);
        } else {
            MainRegistry_LOGGER.debug(line, name, id, cls, live, gen);
        }
    }

    /**
     * Whole-world desync watchdog: if {@code RenderSystem} considers a
     * {@link ShaderInstance} current while {@code GL_CURRENT_PROGRAM == 0}
     * (after an unmanaged reset by Oculus), the next vanilla {@code apply()}
     * would skip binding and stop redrawing the world.
     *
     * <p>Called on {@code RenderLevelStageEvent} handlers before vanilla
     * {@code apply()} calls so subsequent draws issue a real {@code glUseProgram}.</p>
     */
    public static void enforceGlProgramConsistency() {
        try {
            ShaderInstance current = com.mojang.blaze3d.systems.RenderSystem.getShader();
            if (current != null && GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == 0) {
                current.clear();
            }
        } catch (Exception ignored) {
        }
    }

    // -- Iris DepthColorStorage watchdog -------------------------------------
    // The DepthColorStorage reflection (dual-package lookup) lives in
    // IrisReflectionBridge - the single reflection point.

    /**
     * Reads whether Iris / Oculus has locked depth and color writes via {@code DepthColorStorage}.
     * The onTail mixin sets this lock on EVERY apply of an unknown mod ShaderInstance;
     * while locked, GlStateManager._colorMask and GlStateManager._depthMask calls are cancelled.
     * Returns true if locked, false if unlocked, null if Iris/Oculus is absent or unavailable.
     */
    @org.jetbrains.annotations.Nullable
    public static Boolean irisDepthColorDisabled() {
        try {
            IrisReflectionBridge.ensureDepthColorReflected();
            return IrisReflectionBridge.depthColorIsLocked();
        } catch (VirtualMachineError t) {
            throw t;
        } catch (Throwable t) {
            logOnceProbeIssue("irisDepthColorDisabled", t, false);
            return null;
        }
    }

    /**
     * Forcibly resets Iris masking (disableDepthColor): unlocks DepthColorStorage,
     * clears depthColorLocked, and restores colorMask + depth test via the managed API.
     * Called at the end of our late passes so the end of the frame goes through the
     * vanilla present again.
     */
    public static void forceIrisDepthColorEnabled() {
        if (forceIrisDepthColorEnabledCore(true)) {
            MainRegistry_LOGGER.info("HBM iris DepthColorStorage reset (was masking)");
        }
    }

    /**
     * Per-draw variant used by the NtDirectPass window (VertexBufferMixin) - no logging
     * and preserves the RenderType's configured depth write state instead of forcing depthMask(true).
     */
    public static void forceIrisDepthColorEnabledQuiet() {
        forceIrisDepthColorEnabledCore(false);
    }

    private static boolean forceIrisDepthColorEnabledCore(boolean resetFullMasks) {
        IrisReflectionBridge.ensureDepthColorReflected();
        boolean unlocked = false;
        try {
            Boolean disabled = irisDepthColorDisabled();
            if (disabled == null || disabled) {
                unlocked = IrisReflectionBridge.depthColorUnlock();
            }
        } catch (Throwable ignored) {
        }
        if (resetFullMasks) {
            try {
                com.mojang.blaze3d.systems.RenderSystem.colorMask(true, true, true, true);
                com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
                com.mojang.blaze3d.platform.GlStateManager._enableDepthTest();
            } catch (Exception ignored) {
            }
        }
        return unlocked;
    }

    /**
     * Resets the static {@code ShaderInstance.lastProgramId} cache to {@code -1}
     * so the next {@code apply()} performs a real {@code glUseProgram}.
     *
     * <p>Invariant: Oculus clears GL program 0 at frame start before sky rendering.
     * If the previous frame ended with {@code position_color}, the sky's
     * {@code apply()} would skip rebinding and leave the frame at clear color.
     * Resetting {@code lastProgramId} at end-of-frame forces an honest bind.</p>
     *
     * <p>Located by static {@code int} field inspection so reflection works under
     * both Mojang and SRG mappings.</p>
     */
    public static void invalidateStaticProgramCache() {
        try {
            if (lastProgramIdField == null) {
                java.lang.reflect.Field fallback = null;
                for (java.lang.reflect.Field f : ShaderInstance.class.getDeclaredFields()) {
                    if (f.getType() == int.class && java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            && !java.lang.reflect.Modifier.isFinal(f.getModifiers())
                            && !f.isSynthetic()) {
                        String n = f.getName();
                        if ("lastProgramId".equals(n) || "f_173327_".equals(n)) {
                            f.setAccessible(true);
                            lastProgramIdField = f;
                            break;
                        }
                        if (fallback == null) {
                            fallback = f;
                        }
                    }
                }
                if (lastProgramIdField == null && fallback != null) {
                    fallback.setAccessible(true);
                    lastProgramIdField = fallback;
                }
            }
            if (lastProgramIdField != null) {
                lastProgramIdField.setInt(null, -1);
            }
        } catch (Exception t) {
            // vanilla class - never absent; a failure here means the sky-black-screen
            // fix is silently dead (mapping/access mismatch) - surface it once
            logOnceProbeIssue("invalidateStaticProgramCache", t, true);
        }
    }

    private static java.lang.reflect.Field lastProgramIdField;

    /**
     * Restores the standard texture bindings via vanilla managed calls: block
     * atlas (TU0), overlay (TU1), and lightmap (TU2). Prevents black textures
     * when Oculus leaves physical texture units at 0 while {@code GlStateManager}'s
     * cache still considers them bound. Call early in the frame (before entities).
     */
    public static void restoreVanillaTextureBindings() {
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            // Switch active unit BEFORE each managed bind: turnOnLightLayer() / setupOverlayColor()
            // bind onto whichever unit is currently active in GlStateManager.
            com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            mc.gameRenderer.overlayTexture().setupOverlayColor(); // TU1 managed
            com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            mc.gameRenderer.lightTexture().turnOnLightLayer();    // TU2 managed
            com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            mc.getTextureManager().getTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)
                    .bind(); // TU0 managed
        } catch (Exception ignored) {
        }
    }

    /**
     * Forces an honest resync of the blend factors.
     *
     * <p>GlStateManager._blendFuncSeparate NO-OPS when the factors match the
     * cache. If the cache diverged from the physical state (anyone in the
     * frame - our RenderTypes, foreign mods, the previous frame's state),
     * vanilla draws with NON-STANDARD blending break silently:</p>
     * <ul>
     *   <li>the vignette (multiply ZERO/ONE_MINUS_SRC_COLOR) draws with normal
     *       blending - its quad lands on screen as an opaque dark layer
     *       ("black screen");</li>
     *   <li>sun/moon (additive SRC_ALPHA/ONE) - "black squares" around them.</li>
     * </ul>
     * <p>The (0,0,0,0) sentinel guarantees a real GL call, then the vanilla
     * default is restored. No draws happen between the two calls - safe.</p>
     */
    public static void forceHonestBlendState() {
        try {
            com.mojang.blaze3d.platform.GlStateManager._blendFuncSeparate(0, 0, 0, 0);
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        } catch (Exception ignored) {
        }
    }

    /**
     * Resets the static cache of {@code com.mojang.blaze3d.shaders.BlendMode.lastApplied}.
     *
     * <p>How it breaks: {@code ShaderInstance.apply()} (1.20.1, line ~337) applies
     * the blend from the shader JSON. Our custom shaders (nuke_cloud/nuke_add)
     * carry NON-opaque modes (alpha/additive) - after their apply() the cache
     * stays non-opaque. The next VANILLA shader without blend in its json
     * (position_tex etc., opaque) sees the opacity change and calls
     * RenderSystem.disableBlend() - silently killing blending for vanilla draws
     * that enabled it manually: the vignette (multiply) renders as an opaque
     * dark texture fullscreen ("black screen" on Fancy), sun/moon (additive) as
     * black squares, translucent GUI layers as black slabs. The reset restores
     * the canonical vanilla position_tex blend instance (see
     * {@link #resetBlendModeToOpaque}), so vanilla apply() calls see an equal
     * lastApplied and stop clobbering manually-set blending.</p>
     */
    public static void invalidateBlendModeCache() {
        resetBlendModeToOpaque();
    }

    /**
     * Canonical vanilla {@code BlendMode} matching what
     * {@code ShaderInstance.parseBlendNode()} constructs for {@code position_tex.json}
     * (3-arg {@code BlendMode(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, FUNC_ADD)}:
     * {@code separateBlend=false, opaque=false}). Must not use the 5-arg constructor
     * or {@code (ONE, ZERO)} alpha factors, otherwise {@code position_tex.blend.equals()}
     * fails inside {@code Gui.renderVignette()} and overwrites the multiply blend.
     */
    private static final com.mojang.blaze3d.shaders.BlendMode VANILLA_DEFAULT_BLEND_MODE =
            new com.mojang.blaze3d.shaders.BlendMode(
                    org.lwjgl.opengl.GL11.GL_SRC_ALPHA,
                    org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA,
                    org.lwjgl.opengl.GL14.GL_FUNC_ADD);

    private static java.lang.reflect.Field blendModeLastAppliedField;

    /**
     * Directly writes Mojang's static {@code BlendMode.lastApplied} (supports both
     * Mojang names and 1.20.1 SRG {@code f_85499_}, with a static-field fallback).
     *
     * <p>Invariant: {@code BlendMode.apply()} only updates {@code lastApplied} when
     * {@code lastApplied == null} or the opaque flag changes, so calling {@code apply()}
     * after another non-opaque custom shader would leave stale blend state cached.</p>
     *
     * @return {@code true} if the field was written, {@code false} if reflection failed.
     */
    private static boolean forceBlendModeLastApplied(com.mojang.blaze3d.shaders.BlendMode value) {
        try {
            if (blendModeLastAppliedField == null) {
                java.lang.reflect.Field fallback = null;
                for (java.lang.reflect.Field f : com.mojang.blaze3d.shaders.BlendMode.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())
                            && f.getType() == com.mojang.blaze3d.shaders.BlendMode.class
                            && !f.isSynthetic()) {
                        String n = f.getName();
                        if ("lastApplied".equals(n) || "f_85499_".equals(n)) {
                            f.setAccessible(true);
                            blendModeLastAppliedField = f;
                            break;
                        }
                        if (fallback == null) {
                            fallback = f;
                        }
                    }
                }
                if (blendModeLastAppliedField == null && fallback != null) {
                    fallback.setAccessible(true);
                    blendModeLastAppliedField = fallback;
                }
            }
            if (blendModeLastAppliedField == null) {
                return false;
            }
            blendModeLastAppliedField.set(null, value);
            return true;
        } catch (Throwable t) {
            logOnceProbeIssue("blendModeLastApplied", t, false);
            return false;
        }
    }

    /**
     * Resets Mojang's static {@code BlendMode.lastApplied} to the exact instance
     * parsed from {@code position_tex.json} ({@code opaque=false},
     * {@code SRC_ALPHA -> ONE_MINUS_SRC_ALPHA}, {@code separateBlend=false}).
     * Prevents {@code Gui.renderVignette()} from detecting a blend mismatch and
     * overwriting the vignette multiply blend with opaque alpha blending.
     */
    public static void resetBlendModeToOpaque() {
        try {
            IrisReflectionBridge.blendModeUnlock();
            // The (0,0,0,0) sentinel forces a real GL call even when the GlStateManager
            // blend cache has diverged from the physical state, then restores the
            // vanilla default factors - no draws happen between the two calls.
            forceHonestBlendState();
            // Record the canonical instance directly (see forceBlendModeLastApplied for
            // why a plain apply() would silently skip the lastApplied assignment).
            if (!forceBlendModeLastApplied(VANILLA_DEFAULT_BLEND_MODE)) {
                VANILLA_DEFAULT_BLEND_MODE.apply(); // reflection unavailable - best effort
            }
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        } catch (Exception ignored) {
        }
    }

    /**
     * One-time logger for silent probe failures: DEBUG when the target mod is
     * absent, WARN when an active compatibility fix fails.
     */
    private static final java.util.HashSet<String> PROBE_ISSUE_LOGGED = new java.util.HashSet<>();

    private static void logOnceProbeIssue(String site, Throwable t, boolean warn) {
        synchronized (PROBE_ISSUE_LOGGED) {
            if (PROBE_ISSUE_LOGGED.add(site)) {
                String detail = t == null ? "expected (mod absent/relocated or mapping mismatch)"
                        : t.toString();
                if (warn) {
                    MainRegistry_LOGGER.warn("[HBM-M] ShaderBindResync: '{}' failed once - compat fix inactive ({})",
                            site, detail);
                } else {
                    MainRegistry_LOGGER.debug("[HBM-M] ShaderBindResync: '{}' failed once ({})", site, detail);
                }
            }
        }
    }

    /**
     * Safe wrapper around {@link ShaderInstance#apply()} for Iris
     * {@code ExtendedShader} instances whose sampler/image bindings can throw
     * {@code IllegalStateException: Tried to use a destroyed GlResource} when the
     * pipeline was rebuilt or the render phase moved on.
     *
     * @return {@code true} if {@code apply()} completed without throwing.
     */
    public static boolean tryApply(ShaderInstance shader) {
        if (shader == null) return false;
        try {
            ensureFreshBind(shader);
            shader.apply();
            return true;
        } catch (IllegalStateException e) {
            if (isDestroyedGlResource(e)) {
                IrisExtendedShaderAccess.invalidateShaderCache();
                IrisRenderBatch.invalidateCaches();
                MainRegistry_LOGGER.debug("ShaderBindResync: apply failed (destroyed GlResource), caches invalidated");
            }
            return false;
        } catch (Throwable t) {
            MainRegistry_LOGGER.debug("ShaderBindResync: apply failed ({})", t.toString());
            return false;
        }
    }

    private static boolean isDestroyedGlResource(Throwable t) {
        String msg = t.getMessage();
        return msg != null && msg.contains("destroyed GlResource");
    }

    private static final org.slf4j.Logger MainRegistry_LOGGER =
            com.hbm_m.main.MainRegistry.LOGGER;
}

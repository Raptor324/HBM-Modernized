package com.hbm_m.client.render.shader;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.hbm_m.client.render.GlVaoSafety;
import com.hbm_m.client.render.IrisCompanionMesh;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
@OnlyIn(Dist.CLIENT)
public final class IrisRenderBatch implements AutoCloseable {

    private static final IrisRenderBatch INSTANCE = new IrisRenderBatch();
    private static IrisRenderBatch ACTIVE;

    /** Outer-call wrapper that does nothing on close - only the outer {@link #begin} call gets the real instance. */
    private static final IrisRenderBatch NOOP_NESTED = new IrisRenderBatch();

    private boolean isOuter;
    /**
     * True for persistent main-pass batches that outlive the caller's
     * try-with-resources scope so every BlockEntity in the pass shares one
     * {@code shader.apply()} / {@code clear()} pair. Closed lazily on pass change
     * in {@link #begin} or at {@code RenderLevelStageEvent.AFTER_LEVEL} via
     * {@link #closePersistentIfActive()}.
     * <p>
     * Invariant: draws execute eagerly inside {@link #drawCompanion} because
     * lazy teardown runs after Iris has already swapped framebuffers and unbound
     * the shader program. See {@code docs/postmortems/oculus-compat-and-shader-compile.md}.
     */
    private boolean isPersistent;

    /** Pass identity of the active persistent batch - used to detect pass changes. */
    private boolean isShadowPass;

    private ShaderInstance shader;
    private int previousBlockEntityId;
    private int previousVao;
    private int previousArrayBuffer;
    private int previousActiveTexture;
    private boolean previousCullEnabled;
    private boolean previousDepthTest;
    private int previousDepthFunc;
    private boolean previousDepthMask;
    private IrisPhaseGuard phaseGuard;

    /**
     * Cached per-shader uniform handles, keyed by both {@code ShaderInstance}
     * identity and {@link IrisExtendedShaderAccess#getPipelineGeneration()} to
     * guard against GL program ID recycling across pipeline rebuilds.
     * See {@code docs/postmortems/oculus-compat-and-shader-compile.md}.
     */
    private int cachedShaderProgram = -1;
    private ShaderInstance cachedShaderInstance;
    private long cachedPipelineGeneration = -1L;
    private IrisDerivedMatrixUniforms.Locations matrixLocs = IrisDerivedMatrixUniforms.Locations.NONE;

    /** Scratch float view of the quantized corner UV2 (0..240). */
    private final float[] cornerFloat16 = new float[16];

    /**
     * Per-instance state caches - let us elide redundant GL calls when consecutive
     * draws share VAO / lightmap. Reset in {@link #setupOuter} on every batch start.
     */
    private int lastBoundVao = -1;
    private int lastBlockU = Integer.MIN_VALUE;
    private int lastSkyV = Integer.MIN_VALUE;

    /** Rolling cursor for lightmap slots in per-vertex mode (per batch). */

    private IrisRenderBatch() {}

    /**
     * @return the currently-open batch, or {@code null} if no batch is active.
     */
    public static IrisRenderBatch active() {
        return ACTIVE;
    }

    /**
     * @return {@code true} if a batch session is currently open. When {@code true}
     *         per-part renderers should call {@link #drawCompanion} on {@link #active()}
     *         instead of running their full standalone {@code apply}/{@code clear} path.
     */
    public static boolean isActive() {
        return ACTIVE != null;
    }

    /**
     * Opens a batch session for the given pass. Returns {@code null} if no usable
     * Iris {@code ExtendedShader} could be resolved, in which case callers must
     * fall back to per-call rendering.
     * <p>
     * Main-pass batches are persistent (one {@code apply()}/{@code clear()} per
     * frame, torn down on pass change or {@link #closePersistentIfActive()});
     * shadow-pass batches are scoped to one BER's try-with-resources so state
     * never leaks across pass boundaries. Draws execute eagerly inside
     * {@link #drawCompanion}.
     *
     * @param shadowPass        whether we are inside Iris's shadow pass - selects
     *                          {@code SHADOW_*} variants of the entity shader
     * @param projectionMatrix  projection matrix to upload once into the shader
     */
    public static IrisRenderBatch begin(boolean shadowPass, Matrix4f projectionMatrix) {
        // Shadow pass uses a non-persistent batch scoped to one BER to amortize
        // apply()/clear() across its parts without leaking state across pass
        // boundaries (unlike per-part putBulkData via bufferSource).
        // See docs/postmortems/oculus-compat-and-shader-compile.md

        // Pass-change detection: if the active batch's pass differs from the
        // requested one, tear it down before opening the new one. Covers BOTH
        // persistent (main lingering into next frame's shadow) and non-persistent
        // (leaked shadow batch) — a stale cross-pass ACTIVE must never survive.
        if (ACTIVE != null && ACTIVE.isShadowPass != shadowPass) {
            ACTIVE.actuallyClose();
        }

        // Same-pass nested call - every subsequent BE in the same pass piggy-backs
        // on the existing persistent batch via active().
        if (ACTIVE != null && ACTIVE.isPersistent) {
            return NOOP_NESTED;
        }

        // Defensive: a non-persistent (shadow) batch is ACTIVE - nested call
        // within the same BER piggy-backs; only the outer try-with-resources
        // (which received the real INSTANCE) closes it.
        if (ACTIVE != null) {
            return NOOP_NESTED;
        }

        ShaderInstance shader = IrisExtendedShaderAccess.getBlockShader(shadowPass);
        if (shader == null) {
            return null;
        }
        INSTANCE.isShadowPass = shadowPass;
        try {
            INSTANCE.setupOuter(shader, projectionMatrix);
            // Main pass - persistent (one apply per frame, closed in
            // presentAfterBlockEntities / AFTER_LEVEL / on phase change).
            // Shadow pass - only for the duration of one BER (closed by close()).
            INSTANCE.isPersistent = !shadowPass;
            ACTIVE = INSTANCE;
            return shadowPass ? INSTANCE : NOOP_NESTED;
        } catch (Throwable t) {
            MainRegistry.LOGGER.warn("IrisRenderBatch.begin ({}) failed ({}), falling back to per-call path",
                    shadowPass ? "shadow" : "main", t.toString());
            INSTANCE.tryRestoreState();
            INSTANCE.isPersistent = false;
            INSTANCE.isShadowPass = false;
            return null;
        }

    }

    /**
     * Closes any batch (persistent main or leaked non-persistent shadow) still
     * active at end-of-frame checkpoints. Called from {@code RenderLevelStageEvent
     * .AFTER_BLOCK_ENTITIES}/{@code AFTER_LEVEL} as the safety net for the LAST
     * batch of every frame. A non-persistent shadow batch is normally closed by
     * its BER's try-with-resources; if an exceptional path leaked one, closing
     * it here prevents a stale shadow-programmed ACTIVE from servicing the next
     * frame's main-pass BEs.
     */
    public static void closePersistentIfActive() {
        if (ACTIVE != null) {
            ACTIVE.actuallyClose();
        }
    }

    /**
     * Whether this batch is rendering into Iris's shadow pass. Lets callers
     * skip the expensive 8-corner {@link com.hbm_m.client.render.LightSampleCache}
     * sampling and the {@code writeInstanceLightmap}/{@code uploadLightmapRange}
     * pair that produces no visible output in shadow (depth-only) but dominates
     * the frame's CPU profile and poisons the light cache with shadow-camera
     * state. Use together with
     * {@link com.hbm_m.client.render.compat.ShaderCompatibilityDetector#isRenderingShadowPass()}
     * when no batch is active.
     */
    public boolean isShadowPass() {
        return isShadowPass;
    }

    private void setupOuter(ShaderInstance shader, Matrix4f projectionMatrix) {
        this.isOuter = true;
        this.shader = shader;

        this.previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        this.previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        this.previousActiveTexture = GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);
        this.previousCullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        this.previousDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        this.previousDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        this.previousDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        this.previousBlockEntityId = IrisExtendedShaderAccess.setCurrentRenderedBlockEntity(0);

        this.phaseGuard = IrisPhaseGuard.pushBlockEntities();

        RenderSystem.setShader(() -> shader);

        if (shader.PROJECTION_MATRIX != null) {
            shader.PROJECTION_MATRIX.set(projectionMatrix);
        }
        if (shader.MODEL_VIEW_MATRIX != null) {
            shader.MODEL_VIEW_MATRIX.set(IDENTITY);
        }

        Uniform fogStart = shader.getUniform("FogStart");
        if (fogStart != null) fogStart.set(RenderSystem.getShaderFogStart());
        Uniform fogEnd = shader.getUniform("FogEnd");
        if (fogEnd != null) fogEnd.set(RenderSystem.getShaderFogEnd());
        Uniform fogColor = shader.getUniform("FogColor");
        if (fogColor != null) {
            float[] fc = RenderSystem.getShaderFogColor();
            fogColor.set(fc[0], fc[1], fc[2], fc[3]);
        }
        Uniform sampler0 = shader.getUniform("Sampler0");
        if (sampler0 != null) sampler0.set(0);

        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        Minecraft.getInstance().gameRenderer.overlayTexture().setupOverlayColor();
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        var blockAtlas = Minecraft.getInstance().getTextureManager()
                .getTexture(TextureAtlas.LOCATION_BLOCKS);
        com.mojang.blaze3d.systems.RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        com.mojang.blaze3d.systems.RenderSystem.bindTexture(blockAtlas.getId());

        if (!ShaderBindResync.tryApply(shader)) {
            throw new IllegalStateException("ExtendedShader.apply() failed (destroyed GlResource or invalid pipeline phase)");
        }

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();

        int programId = shader.getId();
        long currentGen = IrisExtendedShaderAccess.getPipelineGeneration();
        if (cachedShaderProgram != programId
                || cachedShaderInstance != shader
                || cachedPipelineGeneration != currentGen) {
            cachedShaderProgram = programId;
            cachedShaderInstance = shader;
            cachedPipelineGeneration = currentGen;
            matrixLocs = IrisDerivedMatrixUniforms.resolve(shader);
        }

        lastBoundVao = -1;
        lastBlockU = Integer.MIN_VALUE;
        lastSkyV = Integer.MIN_VALUE;

        // Snapshot the gbuffer/shadow FB for the instanced Iris path: the pack
        // apply above has bound the correct FB - this is the only guaranteed
        // moment (see IrisInstancedShaders.captureLiveFramebuffer).
        IrisInstancedShaders.captureLiveFramebuffer(isShadowPass);
    }

    /**
     * Reusable identity matrix for the placeholder MODEL_VIEW_MATRIX uniform; the
     * real per-instance matrix is uploaded inside {@link #drawCompanion}.
     */
    private static final Matrix4f IDENTITY = new Matrix4f();

    /**
     * Binds the companion VAO and resolves Iris-extended attribute pointers.
     * The CPU {@link #lastBoundVao} cache can diverge from the real GL binding
     * when Embeddium/Iris rebind VAO 0 between draws in the same batch.
     */
    private void bindCompanionVao(IrisCompanionMesh companion, int targetVao) {
        if (shader == null || !companion.isBuilt()) return;
        if (lastBoundVao != targetVao) {
            GlStateManager._glBindVertexArray(targetVao);
            companion.prepareForShader(shader.getId());
            lastBoundVao = targetVao;
            lastBlockU = Integer.MIN_VALUE;
            lastSkyV = Integer.MIN_VALUE;
        }
    }

    /**
     * Unbinds the companion VAO before foreign (vanilla/bufferSource) drawing.
     * Also really detaches for persistent batches: vanilla immediate work (text,
     * bufferSource.endBatch of individual BERs) may interleave between our draws
     * and must not inherit our vertex layout. The next drawCompanion rebinds the
     * VAO via the lastBoundVao cache (invalidated here).
     */
    public static void detachCompanionVaoForVanillaWork() {
        IrisRenderBatch b = ACTIVE;
        if (b != null && b.isOuter) {
            GlVaoSafety.bindVertexArray(b.previousVao);
            b.lastBoundVao = -1;
        }
    }

    /**
     * Issues a single draw using the active batch shader. Updates only the per-instance
     * uniforms ({@code ModelViewMat}, {@code iris_ModelViewMatInverse}, {@code iris_NormalMat})
     * and the per-draw lightmap UV2 attribute constant.
     * <p>
     * Must be called from within a {@link #begin}/{@link #close} pair on the OUTER
     * batch returned by {@link #active()}. The work happens eagerly under the
     * caller's still-bound shader program - deferring to teardown is unsafe
     * because Iris swaps framebuffer + program between shadow and main passes
     * before our lazy {@code actuallyClose()} runs.
     */
    public void drawCompanion(IrisCompanionMesh companion, Matrix4f modelView, int packedLight) {
        if (!isOuter || shader == null) return;
        if (companion == null || !companion.isBuilt()) return;
        int targetVao = companion.getVaoId();
        int targetIndexCount = companion.getIndexCount();
        if (targetVao <= 0 || targetIndexCount <= 0) return;

        // Persistent shadow batches outlive multiple BE dispatches, and the Iris
        // BlockEntityRenderDispatcher mixin overwrites CapturedRenderingState
        // .currentBlockEntity with each BE's id before its render() is called.
        // We set 0 once in setupOuter() (correct for BE #1) but for BE #2+ that
        // 0 has been clobbered by the mixin to the foreign id. Pack shaders that
        // branch on `blockEntityId / 100` (BSL emissive recolor, end-portal,
        // etc.) then mis-classify our draws. Force 0 here on every draw for
        // persistent batches; the call is cheap with the MethodHandle path
        // (one virtual invokeExact, no boxing).
        if (isPersistent) {
            IrisExtendedShaderAccess.setCurrentRenderedBlockEntity(0);
        }

        bindCompanionVao(companion, targetVao);
        // Cheap no-op in constant mode (early-return on a flag), but required
        // on the per-vertex -> constant transition within the same batch (main pass).
        companion.restoreConstantLightmap();

        IrisDerivedMatrixUniforms.uploadDerivedMatrices(matrixLocs, modelView);

        int uv2Loc = companion.getUv2Location();
        if (uv2Loc != -1) {
            // ivec2 attribute - must use the integer pipeline. See IrisCompanionMesh
            // for the full rationale.
            int blockU = Math.max(0, Math.min(240, packedLight & 0xFFFF));
            int skyV   = Math.max(0, Math.min(240, (packedLight >>> 16) & 0xFFFF));
            // Elide redundant attribute updates when adjacent parts share lightmap values.
            if (blockU != lastBlockU || skyV != lastSkyV) {
                GL30.glVertexAttribI2i(uv2Loc, blockU, skyV);
                lastBlockU = blockU;
                lastSkyV = skyV;
            }
        }

        GL11.glDrawElements(GL11.GL_TRIANGLES, targetIndexCount, GL11.GL_UNSIGNED_INT, 0);
        if (!isShadowPass) CinematicLighting.queue(companion, modelView, false);
        // Keep VAO/lightmap bindings active across draws until close() or an explicit
        // vanilla boundary (detachCompanionVaoForVanillaWork) to avoid per-part rebind churn.
    }

    /**
     * Variant of {@link #drawCompanion(IrisCompanionMesh, Matrix4f, int)} that
     * uses <b>per-vertex</b> lightmap UV2 derived by trilinear interpolation
     * from the 8 world-space corner samples in {@code cornerUV16}.
     * <p>
     * The companion mesh must support the per-vertex lightmap path
     * ({@link IrisCompanionMesh#supportsPerVertexLightmap()}) - it bakes
     * trilinear weights per vertex at build time so this call only pays the
     * per-instance combine + single {@code glBufferSubData}. When the mesh
     * doesn't support it (build failed, unusual vertex format) we fall back
     * transparently to the legacy constant-UV2 path using
     * {@code packedLightFallback}.
     * <p>
     * Why this is the right default under Iris: pack shaders read {@code vaUV2}
     * per vertex anyway, so supplying per-vertex values gives a smooth
     * in-mesh gradient at zero GPU cost over the constant-UV2 path - we only
     * trade a few dozen kilobytes of per-frame CPU arithmetic for proper
     * block-light response across multi-block machines. A torch on one side
     * of an Advanced Assembler now visibly brightens just that side.
     *
     * @param companion            the companion mesh to draw (must be built)
     * @param modelView            per-instance ModelView (same as the constant
     *                             path); {@code iris_ModelViewMatInverse} /
     *                             {@code iris_NormalMat} are derived from it
     * @param cornerUV16           {@code [c0.blockU, c0.skyV, c1.blockU, ...
     *                             c7.skyV]} - 16 floats, typically produced
     *                             by {@code LightSampleCache.getOrSample8}
     * @param packedLightFallback  packed light to use when the per-vertex
     *                             path can't run (companion mesh doesn't
     *                             support it); ignored on the happy path
     */
    public void drawCompanionWithPerVertexLight(IrisCompanionMesh companion,
                                                Matrix4f modelView,
                                                float[] cornerUV16,
                                                int packedLightFallback) {
        if (!isOuter || shader == null) return;
        if (companion == null || !companion.isBuilt()) return;
        int targetVao = companion.getVaoId();
        int targetIndexCount = companion.getIndexCount();
        if (targetVao <= 0 || targetIndexCount <= 0) return;

        // Fall back to the constant-UV2 path if the companion can't do per-
        // vertex (e.g. degenerate geometry, no weights). Never silently no-op
        // on a path users are expecting to see output from.
        if (!companion.supportsPerVertexLightmap() || cornerUV16 == null || cornerUV16.length < 16) {
            drawCompanion(companion, modelView, packedLightFallback);
            return;
        }

        // Shadow pass short-circuit: shadow shaders only consume depth, and
        // 8-corner sampling during the shadow pass would poison LightSampleCache
        // with shadow-camera state. See docs/postmortems/oculus-compat-and-shader-compile.md
        if (isShadowPass) {
            drawCompanion(companion, modelView, packedLightFallback);
            return;
        }

        if (isPersistent) {
            IrisExtendedShaderAccess.setCurrentRenderedBlockEntity(0);
        }

        bindCompanionVao(companion, targetVao);

        IrisDerivedMatrixUniforms.uploadDerivedMatrices(matrixLocs, modelView);

        // Hash the quantized corner UV2 into a stable key and request a slot that can
        // be reused across draws when the light field repeats (dense farms).
        long key = IrisCompanionMesh.LIGHT_KEY_FNV_OFFSET;
        for (int k = 0; k < 16; k++) {
            int q = Math.round(cornerUV16[k]);
            if (q < 0) q = 0; else if (q > 240) q = 240;
            cornerFloat16[k] = (float) q;
            key = IrisCompanionMesh.lightKeyStep(key, q);
        }
        // Ensure we have a modest slot budget for the per-part path. Unlike the instanced
        // renderer, this path can't cheaply know the total instance count up front, so we
        // keep a fixed minimum and rely on eviction beyond it.
        companion.ensureLightmapCapacity(32);
        long alloc = companion.allocLightmapSlot(key);
        int cachedSlot = (int) (alloc & 0xFFFF_FFFFL);
        boolean reused = (alloc >>> 32) != 0L;
        if (!reused) {
            companion.writeInstanceLightmap(cachedSlot, cornerFloat16);
        }
        companion.finishLightmapWrites();
        companion.activatePerVertexLightmap();
        companion.bindLightmapForInstance(cachedSlot);
        // The constant-UV2 cache is now stale; bust it so a subsequent plain
        // drawCompanion() re-issues glVertexAttribI2i instead of trusting an
        // outdated "last" pair that no longer matches the VAO's state.
        lastBlockU = Integer.MIN_VALUE;
        lastSkyV = Integer.MIN_VALUE;

        GL11.glDrawElements(GL11.GL_TRIANGLES, targetIndexCount, GL11.GL_UNSIGNED_INT, 0);
        if (!isShadowPass) CinematicLighting.queue(companion, modelView, false);
        // No per-draw release (see the comment in drawCompanion): VAO and per-vertex
        // lightmap stay active until close()/an explicit vanilla boundary.
    }

    @Override
    public void close() {
        if (!isOuter) return;
        // Persistent shadow batches deliberately outlive the caller's try-with-resources
        // so we can amortise apply()/clear() across every BE in one shadow pass. They
        // are torn down later by actuallyClose() - either from a pass-change in the
        // next begin() or from the AFTER_LEVEL safety-net.
        if (isPersistent) return;
        actuallyClose();
    }

    /**
     * Real teardown - invoked either from {@link #close} for non-persistent batches,
     * or from the persistent-batch lazy-close paths ({@link #begin} pass-change and
     * {@link #closePersistentIfActive}).
     */
    private void actuallyClose() {
        try {
            if (shader != null) {
                shader.clear();
            }
        } catch (Throwable t) {
            MainRegistry.LOGGER.warn("IrisRenderBatch.close: shader.clear() threw {}", t.toString());
        } finally {
            tryRestoreState();
            isOuter = false;
            isPersistent = false;
            isShadowPass = false;
            shader = null;
            ACTIVE = null;
        }
    }

    private void tryRestoreState() {
        try {
            RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
            GlVaoSafety.bindVertexArray(previousVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
            lastBoundVao = -1;

            if (previousCullEnabled) RenderSystem.enableCull();
            else RenderSystem.disableCull();
            if (previousDepthTest) RenderSystem.enableDepthTest();
            else RenderSystem.disableDepthTest();
            RenderSystem.depthFunc(previousDepthFunc);
            RenderSystem.depthMask(previousDepthMask);
            GlStateManager._activeTexture(previousActiveTexture);

            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
            IrisExtendedShaderAccess.restoreCurrentRenderedBlockEntity(previousBlockEntityId);
            if (phaseGuard != null) {
                phaseGuard.close();
                phaseGuard = null;
            }
        } catch (Throwable t) {
            MainRegistry.LOGGER.error("IrisRenderBatch.tryRestoreState failed", t);
        }
    }

    /**
     * Drops cached uniform handles. Call after a shader pipeline rebuild (F3+T,
     * shader pack swap) so the next {@link #begin} re-resolves them against the
     * fresh program ID. Also force-closes any leftover persistent shadow batch so
     * we never reuse a batch built against a now-deleted shader program.
     */
    public static void invalidateCaches() {
        // Close ANY active batch, not only persistent ones: a non-persistent
        // (shadow) batch leaked by an exception would otherwise keep its shader
        // and per-draw state alive into the next pass. closePersistentIfActive
        // has the same unconditional guard for the same reason; actuallyClose
        // clears ACTIVE itself.
        if (ACTIVE != null) {
            ACTIVE.actuallyClose();
        }
        INSTANCE.cachedShaderProgram = -1;
        INSTANCE.cachedShaderInstance = null;
        INSTANCE.cachedPipelineGeneration = -1L;
        INSTANCE.matrixLocs = IrisDerivedMatrixUniforms.Locations.NONE;
        INSTANCE.lastBoundVao = -1;
        INSTANCE.lastBlockU = Integer.MIN_VALUE;
        INSTANCE.lastSkyV = Integer.MIN_VALUE;
    }
}

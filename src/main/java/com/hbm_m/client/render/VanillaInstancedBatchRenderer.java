package com.hbm_m.client.render;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import java.nio.Buffer;
import java.nio.FloatBuffer;

import com.hbm_m.client.render.shader.ModShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Vanilla (non-Iris) instanced batch renderer: handles
 * {@code flushBatchVanilla}, single-instance vanilla draws,
 * uniform cache management, and brightness calculations.
 * <p>
 * Extracted from {@link InstancedStaticPartRenderer} to reduce
 * class complexity. Holds a reference to the parent renderer
 * for access to shared state (instance buffer, VAO/VBO ids, etc.).
 */

@OnlyIn(Dist.CLIENT)
final class VanillaInstancedBatchRenderer {

    private final InstancedStaticPartRenderer parent;

    /** Scratch MV composite for uploadSingleInstance (rendering is single-threaded). */


    private final Matrix4f fallbackMvTmp = new Matrix4f();
    private final Quaternionf fallbackQuatTmp = new Quaternionf();
    private final float[] fallbackMatBuf = new float[16];

    private ShaderInstance cachedShader = null;
    private int cachedShaderProgramId = -1;
    /**
     * Pipeline generation this uniform cache was built against.
     * Program IDs alone are unsafe as a cache key because GL drivers recycle
     * deleted IDs on pipeline rebuild; pairing with the generation counter
     * guarantees we re-resolve {@link Uniform} handles whenever the underlying
     * GL program was torn down and re-linked.
     */
    private long cachedPipelineGeneration = -1L;
    private Uniform uProjMat;
    private Uniform uModelView;
    private Uniform uFogStart;
    private Uniform uFogEnd;
    private Uniform uFogColor;
    Uniform uBrightness;
    Uniform uFadeAlpha;

    VanillaInstancedBatchRenderer(InstancedStaticPartRenderer parent) {
        this.parent = parent;
    }

    // ── Uniform cache ──────────────────────────────────────────────────

    void updateUniformCache(ShaderInstance shader) {
        int programId = (shader != null) ? shader.getId() : -1;
        long currentGen = com.hbm_m.client.render.shader.IrisExtendedShaderAccess.getPipelineGeneration();
        if (this.cachedShaderProgramId == programId
                && this.cachedShader == shader
                && this.cachedPipelineGeneration == currentGen
                && this.cachedShader != null) return;

        this.cachedShader = shader;
        this.cachedShaderProgramId = programId;
        this.cachedPipelineGeneration = currentGen;
        this.uProjMat = shader.getUniform("ProjMat");
        this.uModelView = shader.getUniform("ModelViewMat");
        this.uFogStart = shader.getUniform("FogStart");
        this.uFogEnd = shader.getUniform("FogEnd");
        this.uFogColor = shader.getUniform("FogColor");
        this.uBrightness = shader.getUniform("Brightness");
        this.uFadeAlpha = shader.getUniform("FadeAlpha");
    }

    void applyCommonUniforms(ShaderInstance shader, Matrix4f projectionMatrix, Matrix4f modelView) {
        updateUniformCache(shader);

        if (uProjMat != null) uProjMat.set(projectionMatrix);
        else if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(projectionMatrix);

        if (uModelView != null) uModelView.set(modelView);
        else if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(modelView);

        if (uFogStart != null) uFogStart.set(RenderSystem.getShaderFogStart());
        if (uFogEnd != null) uFogEnd.set(RenderSystem.getShaderFogEnd());
        if (uFogColor != null) {
            float[] fogColor = RenderSystem.getShaderFogColor();
            uFogColor.set(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
        }
        if (uFadeAlpha != null) uFadeAlpha.set(SingleMeshVboRenderer.getFadeAlpha());
        SingleMeshVboRenderer.applyFadeRampUniforms(shader);
        // Sampler0/Sampler2: {@link SingleMeshVboRenderer#prepareBlockLitSamplers} + bindBlockLitSamplerTextures.
    }

    /**
     * Iris instanced path: sets the iris_ uniforms, switches the program to ours
     * (the pack shader has already bound the FB) and uploads them. Call instead of
     * apply(): ExtendedShader.apply()/clear() would bind their own (dead) FB clones.
     */
    void useIrisProgram(ShaderInstance ours, Matrix4f proj, Matrix4f modelView) {
        updateUniformCache(ours);
        if (uProjMat != null) uProjMat.set(proj);
        if (uModelView != null) uModelView.set(modelView);
        if (uFogStart != null) uFogStart.set(RenderSystem.getShaderFogStart());
        if (uFogEnd != null) uFogEnd.set(RenderSystem.getShaderFogEnd());
        if (uFogColor != null) {
            float[] c = RenderSystem.getShaderFogColor();
            uFogColor.set(c[0], c[1], c[2], c[3]);
        }
        // Distance-fade ramp + anim clock: the vanilla path sets these via
        // applyFadeRampUniforms in applyCommonUniforms - useIrisProgram bypasses
        // apply(), so without this the iris shader kept its JSON defaults forever
        // (0.0 anim time, 1e9 fade start = ramp disabled).
        SingleMeshVboRenderer.applyFadeRampUniforms(ours);
        GlStateManager._glUseProgram(ours.getId());
        if (uProjMat != null) uProjMat.upload();
        if (uModelView != null) uModelView.upload();
        if (uFogStart != null) uFogStart.upload();
        if (uFogEnd != null) uFogEnd.upload();
        if (uFogColor != null) uFogColor.upload();
        // applyFadeRampUniforms only SETS the uniforms (never uploads), so upload
        // each here while our program is bound. ExtendedShader.getUniform resolves
        // the "iris_" prefix internally; missing uniforms resolve null - skipped.
        for (String uName : new String[]{"uStaticFadeStart", "uStaticFadeEnd", "uAnimFadeStart",
                "uAnimFadeEnd", "uAnimTicks", "uPartialTick"}) {
            Uniform u = ours.getUniform(uName);
            if (u != null) u.upload();
        }
    }

    // ── 1.21.1 view-rotation stripping ────────────────────────────────

    //? if >= 1.21.1 {
    /*// On 1.21.1 Mojang moves the camera view rotation (R_cam) into the projection matrix
    // of RenderLevelStageEvent: event.getProjectionMatrix() = P*R_cam. Meanwhile the BER
    // poseStack, from which addInstance extracts InstPos/InstRot, also carries R_cam
    // (mat = R_cam * T(blockPos - cameraPos) * perBELocal - see the comment in
    // SingleMeshVboRenderer.render and fillInstanceCornerLight, where R_cam is inverted).
    // The instanced VS builds modelView = T(InstPos)*R(InstRot) == R_cam*T(d)*localRot,
    // and if ProjMat = P*R_cam the result is P*R_cam*R_cam*T(d)*localRot = P*R_cam^2*...
    // -> double rotation. Symptom: the model "flies" across the screen, correct only at
    // yaw=180/0 (where R_cam^2 ~ I). Fix: strip R_cam from the event projection before upload.
    //
    // IMPORTANT: strip ONLY the event projection (from flushBatchVanilla/flushBatchIris).
    // RenderSystem.getProjectionMatrix() on 1.21.1 does NOT contain R_cam (pure P there) -
    // it is used by renderSingleVanilla and SingleMeshVboRenderer.render (non-instanced BER),
    // where R_cam is applied once via the poseStack ModelViewMat. Stripping there breaks it.
    private final org.joml.Matrix4f strippedProjection = new org.joml.Matrix4f();
    private final org.joml.Matrix4f invViewRotTmp = new org.joml.Matrix4f();
    *///?}

    Matrix4f stripViewRotationForInstanced(Matrix4f projection) {
        // Per vanilla GameRenderer.renderLevel on 1.21.1, the event projection is P*bob
        // WITHOUT R_cam (R_cam is passed separately as the frustumMatrix argument and lives
        // in modelViewStack). Multiplying by P * R_cam^-1 corrupted the projection ->
        // instanced models flew across the screen.
        return projection;
    }

    /** Re-enable mesh + instance attribs (chunk/MDI passes may disable UV0). */
    void enableVertexAttribsForDraw() {
        for (int i = 0; i <= parent.instanceAttribLast; i++) {
            GL20.glEnableVertexAttribArray(i);
        }
    }

    /**
     * Invalidates the cached shader and Iris uniform locations.
     * Called when the Iris pipeline rebuilds.
     */
    void invalidateShaderCache() {
        this.cachedShader = null;
        this.cachedShaderProgramId = -1;
        this.cachedPipelineGeneration = -1L;
        this.uProjMat = null;
        this.uModelView = null;
        this.uFogStart = null;
        this.uFogEnd = null;
        this.uFogColor = null;
        this.uBrightness = null;
        this.uFadeAlpha = null;
    }

    Uniform getModelViewUniform() {
        return uModelView;
    }

    // ── Brightness ─────────────────────────────────────────────────────

    float brightnessFromUV(float blockU, float skyV, float cachedSkyDarken) {
        float blockLight = blockU / 16.0f;
        float skyLight   = skyV   / 16.0f;

        float skyDarken;
        if (cachedSkyDarken >= 0f && cachedSkyDarken <= 1f) {
            skyDarken = cachedSkyDarken;
        } else {
            var level = Minecraft.getInstance().level;
            if (level == null) {
                return Math.max(0.05f, Math.max(blockLight, skyLight) / 15.0f);
            }
            skyDarken = level.getSkyDarken(1.0f);
        }

        float skyBrightness = 0.05f + (skyDarken * 0.95f);
        float effectiveSkyLight = skyLight * skyBrightness;
        float maxLight = Math.max(blockLight, effectiveSkyLight);
        return 0.05f + (maxLight / 15.0f) * 0.95f;
    }

    float calculateBrightness(int packedLight) {
        return calculateBrightness(packedLight, Float.NaN);
    }

    float calculateBrightness(int packedLight, float cachedSkyDarken) {
        int blockLight = LightTexture.block(packedLight);
        int skyLight = LightTexture.sky(packedLight);

        float skyDarken;
        if (cachedSkyDarken >= 0f && cachedSkyDarken <= 1f) {
            skyDarken = cachedSkyDarken;
        } else {
            var level = Minecraft.getInstance().level;
            if (level == null) {
                return Math.max(0.05f, Math.max(blockLight, skyLight) / 15.0f);
            }
            skyDarken = level.getSkyDarken(1.0f);
        }

        float skyBrightness = 0.05f + (skyDarken * 0.95f);
        float effectiveSkyLight = skyLight * skyBrightness;
        float maxLight = Math.max(blockLight, effectiveSkyLight);
        return 0.05f + (maxLight / 15.0f) * 0.95f;
    }

    // ── Single instance upload ─────────────────────────────────────────

    void uploadSingleInstance(PoseStack poseStack, int packedLight,
                              @Nullable BlockEntity blockEntity) {
        // renderSingle writes the record into the shared instanceBuffer - the clean-reuse
        // sync with the coordinator is lost (safety for accidental double use of a renderer).
        parent.noteMdiDispatchLost();
        parent.mdiRecordWriteHappened = true;
        parent.invalidateRoster();
        parent.instanceBuffer.clear();
        // Record in world coordinates (see InstancedStaticPartRenderer.convertToWorldRecord):
        // the camera is applied in the vsh via ModelViewMat = FrameViewState.viewMatrix().
        // convertToWorldRecord takes the RAW pose now (W0 = invViewRot * modelView is
        // applied inside, memoized per frame) - the composed matrix is no longer needed.
        parent.convertToWorldRecord(poseStack.last().pose());

        BlockPos blockPosForSample = (blockEntity != null) ? blockEntity.getBlockPos() : BlockPos.ZERO;
        LightSampleCache.computeLocalPose(poseStack.last().pose(), blockPosForSample, parent.tmpLocalPose);
        long partHash = System.identityHashCode(parent);

        LightSampleCache.getOrSample8(blockEntity, partHash, parent.objBbox, blockPosForSample,
                parent.tmpLocalPose, packedLight, parent.tmpCornerUV);

        parent.memPutInstanceRecordAtBaseFloat(0, parent.objBbox);
        ((Buffer) parent.instanceBuffer).position(parent.instanceDataSize);
        parent.instanceBuffer.flip();
    }

    // ── Vanilla renderSingle ───────────────────────────────────────────

    void renderSingleVanilla(PoseStack poseStack, int packedLight, BlockPos blockPos,
                             @Nullable BlockEntity blockEntity, @Nullable MultiBufferSource bufferSource) {
        ShaderInstance shader = ModShaders.getBlockLitInstancedShader();
        if (shader == null) {
            if (parent.quadsForIris != null && !parent.quadsForIris.isEmpty() && bufferSource != null) {
                float fade = SingleMeshVboRenderer.getFadeAlpha();
                VertexConsumer consumer = bufferSource.getBuffer(fade < 0.99f ? RenderType.translucent() : RenderType.solid());
                PoseStack.Pose pose = poseStack.last();
                for (BakedQuad quad : parent.quadsForIris) {
                    RenderHooks.putBulkData(consumer, pose, quad, 1f, 1f, 1f, fade, packedLight, OverlayTexture.NO_OVERLAY, false);
                }
                return;
            }
            if (parent.ensureOwnGlObjects()) {
                uploadSingleInstance(poseStack, packedLight, blockEntity);
                drawWithSimpleShaderFallback(RenderSystem.getProjectionMatrix(), parent.instanceBuffer, 0, 1);
            }
            return;
        }

        try (RenderStateGuard ignored = RenderStateGuard.snapshot()) {
            uploadSingleInstance(poseStack, packedLight, blockEntity);

            GL30.glBindVertexArray(parent.vaoId);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, parent.instanceVboId);
            // Self-heal the VAO instance attribs (see drawInstanceRange).
            parent.pointInstanceAttribsTo(parent.instanceVboId);
            parent.uploadInstanceStreamToBoundVbo();
            enableVertexAttribsForDraw();

            RenderSystem.setShader(() -> shader);
            // renderSingle is called from a BER (DoorRenderer) - the projection from
            // RenderSystem.getProjectionMatrix() does NOT contain R_cam on 1.21.1 (R_cam
            // is only in event.getProjectionMatrix()). InstPos/InstRot are world-space now,
            // the camera lives in ModelViewMat (R_cam * T(-cam)). Identity on 1.20.1.
            applyCommonUniforms(shader, RenderSystem.getProjectionMatrix(), FrameViewState.viewMatrix());
            SingleMeshVboRenderer.prepareBlockLitSamplers(shader);
            // PROGRAM CACHE DESYNC PROTECTION: Oculus can raw-glUseProgram(0) without
            // clearing static lastProgramId - the next apply() would skip the honest
            // bind and route uniforms/draws to program 0 (black meshes). Same guard as
            // SingleMeshVboRenderer / MdiBatchCoordinator.
            com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);
            shader.apply();
            SingleMeshVboRenderer.bindBlockLitSamplerTextures(shader);

            float fade = parent.instanceBuffer.get(parent.instanceFadeFloatOffset);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            // Managed call: a raw GL11.glDisable(GL_CULL_FACE) did not update the
            // GlStateManager cache, and RenderStateGuard.close() restored cull as a
            // no-op (the cache believed it was still enabled).
            RenderSystem.disableCull();
            // The record's fade slot holds a static MODE sentinel (1.0/0.9999/0.9998),
            // not a per-frame alpha - the raw value never crosses 0.99, so the legacy
            // `fade < 0.99f` gate never enabled blending and single instances (doors
            // outside the batch) rendered fully opaque through the whole fade ring.
            // Evaluate the real alpha with the CPU mirror (same formula as the vsh).
            // Dither mode: never blends - the FSH discards by screen hash.
            boolean ditherFade = com.hbm_m.config.ModClothConfig.get().nucleusDitherFade;
            if (fade < InstancedStaticPartRenderer.FADE_MODE_NONE_DIVIDER && !ditherFade) {
                float px = parent.instanceBuffer.get(0);
                float py = parent.instanceBuffer.get(1);
                float pz = parent.instanceBuffer.get(2);
                double dx = px - FrameViewState.relCamX();
                double dy = py - FrameViewState.relCamY();
                double dz = pz - FrameViewState.relCamZ();
                float alpha = RenderDistanceHelper.evalInstanceAlpha(
                        dx * dx + dy * dy + dz * dz, fade);
                if (alpha < 0.99f) {
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    // A fading single instance (doors outside the batch) is drawn right in the
                    // BER phase - before the MDI bases; without depth writing it would not
                    // depth-reject them. RenderStateGuard will restore the mask.
                    RenderSystem.depthMask(false);
                }
            }

            InstancedGlCompat.glDrawElementsInstancedCompat(GL11.GL_TRIANGLES, parent.indexCount, GL11.GL_UNSIGNED_INT, 0, 1);
            NucleusDebug.recordDraw(1, 1, "Instanced (single)");
        } catch (Exception e) {
            MainRegistry.LOGGER.error("VanillaInstancedBatchRenderer.renderSingleVanilla failed", e);
        } finally {
            com.hbm_m.client.render.shader.ShaderBindResync.resetBlendModeToOpaque();
            parent.instanceBuffer.clear();
        }
    }

    // ── Batch flush ────────────────────────────────────────────────────

    // REGRESSION GUARD: draw order is VAO -> shader -> identity ModelView -> prepareSamplers -> apply -> bind -> draw.
    // Do NOT change the order; do NOT draw without bindBlockLitSamplerTextures after apply (white OBJs).
    void flushBatchVanilla(Matrix4f projectionMatrix) {
        // 1.21.1: the projection from event.getProjectionMatrix() carries R_cam; the instanced
        // VS builds modelView from InstPos/InstRot (also with R_cam) -> double rotation. Strip it.
        Matrix4f proj = stripViewRotationForInstanced(projectionMatrix);
        boolean alreadyFlipped = false;

        MdiBatchCoordinator coord = MdiBatchCoordinator.active();
        if (!parent.isFarLodRenderer()
                && coord != null
                && parent.atlasVertexBytesRetained != null
                && parent.atlasIndicesRetained != null
                && parent.atlasIndexCountRetained > 0
                && !ShaderCompatibilityDetector.isExternalShaderActive()) {
            parent.instanceBuffer.flip();
            alreadyFlipped = true;
            // Clean frame: not a single write into the buffer (skip-write) and the buffer
            // is in sync with the snapshot - the coordinator reuses last frame's record as is.
            if (parent.canSubmitMdiClean()
                    && coord.submitClean(parent, parent.indexCount, parent.instanceCount)) {
                parent.noteMdiDispatched();
                return;
            }
            boolean accepted = coord.submit(parent, parent.indexCount, parent.instanceCount,
                    parent.instanceDataSize, parent.instanceBuffer, parent.instanceCullIndices, parent.instanceOcclusionKeys,
                    parent.atlasVertexBytesRetained, parent.atlasIndicesRetained, parent.atlasIndexCountRetained);
            if (accepted) {
                parent.noteMdiDispatched();
                return;
            }
            parent.noteMdiDispatchLost();
        }

        ShaderInstance shader = ModShaders.getBlockLitInstancedShader();
        if (shader == null) {
            if (!parent.ensureOwnGlObjects()) {
                parent.instanceCount = 0;
                if (parent.instanceBuffer != null) {
                    parent.instanceBuffer.clear();
                }
                return;
            }
            if (!alreadyFlipped) {
                parent.instanceBuffer.flip();
            }
            drawWithSimpleShaderFallback(proj, parent.instanceBuffer, 0, parent.instanceCount);
            return;
        }

        // Tier-2 direct draw ahead (the coordinator either is inactive or rejected
        // the batch): build the renderer's own VAO/VBO/EBO/instance VBO on first
        // need. A pure Tier-1 renderer never gets here - its own GL objects are
        // never created (lazy own-GL, see InstancedStaticPartRenderer).
        if (!parent.ensureOwnGlObjects()) {
            parent.instanceCount = 0;
            if (parent.instanceBuffer != null) {
                parent.instanceBuffer.clear();
            }
            return;
        }

        if (!alreadyFlipped) {
            parent.instanceBuffer.flip();
        }

        // RenderStateGuard snapshots and symmetrically restores VAO,
        // ARRAY_BUFFER, cull, depth test/mask/func and blend+blendFunc -
        // exactly the set that used to be snapshotted manually below.
        try (RenderStateGuard ignored = RenderStateGuard.snapshot()) {
            // Variant G on the direct path (renderers not accepted by the atlas):
            // opaque instances are drawn NOW - before the MDI dispatch; fading ones
            // are copied into the snapshot and picked up by flushFadingVanilla AFTER
            // the multi-draw. Otherwise fading parts write depth before the opaque
            // base from MDI and depth-reject it.
            // Dither mode: no blending - the whole batch draws as one opaque
            // range (the FSH discards fading pixels by screen hash); no
            // partition, no deferred fading phase.
            boolean ditherFade = com.hbm_m.config.ModClothConfig.get().nucleusDitherFade;
            int opaque = ditherFade ? parent.instanceCount
                    // R4-2.3: instance-method wrapper - partitions AND re-points the
                    // renderer's keyed allocator slots at the permuted record positions.
                    : parent.partitionAndRemapAllocator();
            if (opaque < parent.instanceCount) {
                // The partition reordered records (fading present) - the buffer content
                // diverged from the coordinator's snapshot; the clean path is unavailable.
                parent.noteMdiDispatchLost();
            }
            if (opaque > 0) {
                drawInstanceRange(shader, proj, parent.instanceBuffer, 0, opaque);
            }
            parent.deferFading(opaque, parent.instanceCount - opaque);
        } catch (Exception e) {
            MainRegistry.LOGGER.error("Error during instanced flush (vanilla)", e);
        } finally {
            com.hbm_m.client.render.shader.ShaderBindResync.resetBlendModeToOpaque();
            RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
            RenderSystem.setShaderTexture(0, net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        }
    }

    /**
     * Draws {@code count} instances starting at record {@code firstRecord} of buffer
     * {@code data}. The block_lit contract is unchanged: VAO -> shader -> ModelViewMat=V ->
     * prepareSamplers -> apply -> bind -> draw (do NOT change - white OBJs).
     * InstPos/InstRot are world-space: ModelViewMat = R_cam * T(-cam) (FrameViewState).
     * Blend is unnecessary for the opaque range: all fade ~ 1 by partition construction.
     */
    private void drawInstanceRange(ShaderInstance shader, Matrix4f proj, FloatBuffer data,
                                   int firstRecord, int count) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();

        GL30.glBindVertexArray(parent.vaoId);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, parent.instanceVboId);
        int stride = parent.instanceDataSize;
        // Span upload: only changed ranges (orphans are forbidden - skipped spans
        // must keep the old VBO content). Re-point the VAO instance attribs at
        // instanceVboId first: attrib pointers are VAO state, and the phase-2
        // fading draw re-points them at the dedicated fading VBO (a throw there
        // must not leave this phase reading another machine's records).
        parent.pointInstanceAttribsTo(parent.instanceVboId);
        parent.uploadToInstanceVboSpanned(data, firstRecord * stride, 0, count * stride);
        enableVertexAttribsForDraw();

        RenderSystem.setShader(() -> shader);
        // ModelViewMat = V: the instanced VS multiplies world-space InstPos/InstRot by it.
        applyCommonUniforms(shader, proj, FrameViewState.viewMatrix());
        SingleMeshVboRenderer.prepareBlockLitSamplers(shader);
        com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);
        shader.apply();
        SingleMeshVboRenderer.bindBlockLitSamplerTextures(shader);

        InstancedGlCompat.glDrawElementsInstancedCompat(GL11.GL_TRIANGLES, parent.indexCount,
                GL11.GL_UNSIGNED_INT, 0, count);
        NucleusDebug.recordDraw(1, count, "Instanced (direct)");
    }

    /**
     * OpenGL 3.2 Core (GLSL 1.50) fallback when {@code block_lit_instanced} is unavailable:
     * draws each queued instance with {@code block_lit_simple} using per-instance uniforms
     * and plain {@code glDrawElements} (no GL 3.3+ {@code glVertexAttribDivisor} or GLSL 3.30).
     */
    private void drawWithSimpleShaderFallback(Matrix4f proj, FloatBuffer data, int firstRecord, int count) {
        if (count <= 0) return;
        ShaderInstance simple = ModShaders.getBlockLitSimpleShader();
        if (simple == null) {
            if (!InstancedStaticPartRenderer.warnedInstancedShaderNullFlush) {
                InstancedStaticPartRenderer.warnedInstancedShaderNullFlush = true;
                MainRegistry.LOGGER.warn(
                        "InstancedStaticPartRenderer: both block_lit_instanced and block_lit_simple are null, discarding {} instances",
                        count);
            }
            return;
        }
        try (RenderStateGuard ignored = RenderStateGuard.snapshot()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();

            GL30.glBindVertexArray(parent.vaoId);
            GL20.glEnableVertexAttribArray(0);
            GL20.glEnableVertexAttribArray(1);
            GL20.glEnableVertexAttribArray(2);

            RenderSystem.setShader(() -> simple);
            Uniform pMat = simple.getUniform("ProjMat");
            if (pMat != null) pMat.set(proj);
            Uniform mvMat = simple.getUniform("ModelViewMat");
            if (mvMat != null) mvMat.set(FrameViewState.viewMatrix());
            Uniform fogStart = simple.getUniform("FogStart");
            if (fogStart != null) fogStart.set(RenderSystem.getShaderFogStart());
            Uniform fogEnd = simple.getUniform("FogEnd");
            if (fogEnd != null) fogEnd.set(RenderSystem.getShaderFogEnd());
            Uniform fogColor = simple.getUniform("FogColor");
            if (fogColor != null) {
                float[] fc = RenderSystem.getShaderFogColor();
                fogColor.set(fc[0], fc[1], fc[2], fc[3]);
            }
            Uniform fadeU = simple.getUniform("FadeAlpha");
            if (fadeU != null) fadeU.set(1.0f);

            SingleMeshVboRenderer.prepareBlockLitSamplers(simple);
            com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(simple);
            simple.apply();
            SingleMeshVboRenderer.bindBlockLitSamplerTextures(simple);

            int prog = simple.getId();
            int locMv = GL20.glGetUniformLocation(prog, "ModelViewMat");
            int locBboxMin = GL20.glGetUniformLocation(prog, "BboxMin");
            int locBboxSize = GL20.glGetUniformLocation(prog, "BboxSize");
            int locLc01 = GL20.glGetUniformLocation(prog, "LightC01");
            int locLc23 = GL20.glGetUniformLocation(prog, "LightC23");
            int locLc45 = GL20.glGetUniformLocation(prog, "LightC45");
            int locLc67 = GL20.glGetUniformLocation(prog, "LightC67");

            Matrix4f view = FrameViewState.viewMatrix();
            int stride = parent.instanceDataSize;
            for (int i = 0; i < count; i++) {
                int base = (firstRecord + i) * stride;
                float px = data.get(base + InstancedStaticPartRenderer.POS_FLOAT_OFFSET);
                float py = data.get(base + InstancedStaticPartRenderer.POS_FLOAT_OFFSET + 1);
                float pz = data.get(base + InstancedStaticPartRenderer.POS_FLOAT_OFFSET + 2);

                int q0 = Float.floatToRawIntBits(data.get(base + InstancedStaticPartRenderer.QUAT_FLOAT_OFFSET));
                int q1 = Float.floatToRawIntBits(data.get(base + InstancedStaticPartRenderer.QUAT_FLOAT_OFFSET + 1));
                float qx = InstancedStaticPartRenderer.decodeSnorm16(q0 & 0xFFFF);
                float qy = InstancedStaticPartRenderer.decodeSnorm16(q0 >>> 16);
                float qz = InstancedStaticPartRenderer.decodeSnorm16(q1 & 0xFFFF);
                float qw = InstancedStaticPartRenderer.decodeSnorm16(q1 >>> 16);
                fallbackQuatTmp.set(qx, qy, qz, qw);

                fallbackMvTmp.set(view).translate(px, py, pz).rotate(fallbackQuatTmp);
                if (locMv >= 0) {
                    fallbackMvTmp.get(fallbackMatBuf);
                    GL20.glUniformMatrix4fv(locMv, false, fallbackMatBuf);
                }
                if (locBboxMin >= 0) {
                    GL20.glUniform3f(locBboxMin,
                            data.get(base + InstancedStaticPartRenderer.BBOX_MIN_FLOAT_OFFSET),
                            data.get(base + InstancedStaticPartRenderer.BBOX_MIN_FLOAT_OFFSET + 1),
                            data.get(base + InstancedStaticPartRenderer.BBOX_MIN_FLOAT_OFFSET + 2));
                }
                if (locBboxSize >= 0) {
                    GL20.glUniform3f(locBboxSize,
                            Math.max(1e-4f, data.get(base + InstancedStaticPartRenderer.BBOX_SIZE_FLOAT_OFFSET)),
                            Math.max(1e-4f, data.get(base + InstancedStaticPartRenderer.BBOX_SIZE_FLOAT_OFFSET + 1)),
                            Math.max(1e-4f, data.get(base + InstancedStaticPartRenderer.BBOX_SIZE_FLOAT_OFFSET + 2)));
                }
                uploadPackedLightUniform(locLc01, data.get(base + InstancedStaticPartRenderer.LIGHT_FLOAT_OFFSET));
                uploadPackedLightUniform(locLc23, data.get(base + InstancedStaticPartRenderer.LIGHT_FLOAT_OFFSET + 1));
                uploadPackedLightUniform(locLc45, data.get(base + InstancedStaticPartRenderer.LIGHT_FLOAT_OFFSET + 2));
                uploadPackedLightUniform(locLc67, data.get(base + InstancedStaticPartRenderer.LIGHT_FLOAT_OFFSET + 3));

                GL11.glDrawElements(GL11.GL_TRIANGLES, parent.indexCount, GL11.GL_UNSIGNED_INT, 0);
            }
            NucleusDebug.recordDraw(count, count, "Simple GL3.2 fallback");
        } catch (Exception e) {
            MainRegistry.LOGGER.error("Error during GL 3.2 block_lit_simple fallback flush", e);
        } finally {
            com.hbm_m.client.render.shader.ShaderBindResync.resetBlendModeToOpaque();
            RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
            RenderSystem.setShaderTexture(0, net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        }
    }

    private static void uploadPackedLightUniform(int loc, float rawWord) {
        if (loc < 0) return;
        int w = Float.floatToRawIntBits(rawWord);
        GL20.glUniform4f(loc,
                InstancedStaticPartRenderer.decodeLightU8(w),
                InstancedStaticPartRenderer.decodeLightU8(w >>> 8),
                InstancedStaticPartRenderer.decodeLightU8(w >>> 16),
                InstancedStaticPartRenderer.decodeLightU8(w >>> 24));
    }

    /**
     * Phase 2 of the direct path: fading instances deferred by {@link #flushBatchVanilla}.
     * Called AFTER the MDI dispatch (InstancedRenderFrame.flushAllInstancedFading).
     * <p>
     * depthMask(true): depth-write is required for self-overlap within a model
     * (a spike inside an arm housing must not "poke through" while blending).
     * Mutual depth-reject of machines is excluded by sorting: instances within the
     * snapshot are back-to-front (partitionInstancesOpaqueFirst), renderer windows are
     * sorted by the farthest fading instance in {@code MachineSpec.flushFading}.
     */
    void flushFadingVanilla(Matrix4f projectionMatrix, int count) {
        ShaderInstance shader = ModShaders.getBlockLitInstancedShader();
        if (shader == null || parent.fadingSnapshot == null) {
            return;
        }
        Matrix4f proj = stripViewRotationForInstanced(projectionMatrix);
        // Dither mode: no blending anywhere - discarded fragments never write
        // depth, so the deferred phase is order-independent and blend-free.
        boolean ditherFade = com.hbm_m.config.ModClothConfig.get().nucleusDitherFade;
        try (RenderStateGuard ignored = RenderStateGuard.snapshot()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            if (!ditherFade) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
            }

            GL30.glBindVertexArray(parent.vaoId);
            // Span upload of the fading range into the DEDICATED fading VBO -
            // NOT into instanceVboId [0, count): the opaque phase uploaded its
            // records there and synced vboShadow against them; overwriting the
            // region (and the shadow) would destroy the differential-upload
            // cache of both phases whenever fading instances exist.
            parent.uploadToFadingVboSpanned(parent.fadingSnapshot, count * parent.instanceDataSize);
            // Draw from the fading VBO: re-point the VAO instance attribs at it,
            // and restore them to the main instance VBO after the draw (attrib
            // pointers are VAO state - the next opaque phase must keep reading
            // instanceVboId).
            parent.pointInstanceAttribsTo(parent.fadingInstanceVboId);
            enableVertexAttribsForDraw();

            RenderSystem.setShader(() -> shader);
            applyCommonUniforms(shader, proj, FrameViewState.viewMatrix());
            SingleMeshVboRenderer.prepareBlockLitSamplers(shader);
            // PROGRAM CACHE DESYNC PROTECTION: Oculus can raw-glUseProgram(0) without
            // clearing static lastProgramId - the next apply() would skip the honest
            // bind and route uniforms/draws to program 0 (black meshes). Same guard as
            // SingleMeshVboRenderer / MdiBatchCoordinator.
            com.hbm_m.client.render.shader.ShaderBindResync.ensureFreshBind(shader);
            shader.apply();
            SingleMeshVboRenderer.bindBlockLitSamplerTextures(shader);

            InstancedGlCompat.glDrawElementsInstancedCompat(GL11.GL_TRIANGLES, parent.indexCount,
                    GL11.GL_UNSIGNED_INT, 0, count);
            NucleusDebug.recordDraw(1, count, "Instanced (direct)");

            // Restore the VAO instance attribs to the main instance VBO (phase-2
            // drew from the dedicated fading VBO - see the upload above).
            parent.pointInstanceAttribsTo(parent.instanceVboId);

            if (!ditherFade) {
                RenderSystem.disableBlend();
            }
        } catch (Exception e) {
            MainRegistry.LOGGER.error("Error during instanced fading flush (vanilla)", e);
        } finally {
            com.hbm_m.client.render.shader.ShaderBindResync.resetBlendModeToOpaque();
            RenderSystem.setShader(GameRenderer::getRendertypeSolidShader);
            RenderSystem.setShaderTexture(0, net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        }
    }
}

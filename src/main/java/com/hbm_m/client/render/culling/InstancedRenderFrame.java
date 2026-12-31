package com.hbm_m.client.render.culling;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import com.hbm_m.client.render.ClientRenderFlags;
import com.hbm_m.client.render.FrameViewState;
import com.hbm_m.client.render.LightSampleCache;
import com.hbm_m.client.render.MdiBatchCoordinator;
import com.hbm_m.client.render.NucleusDebug;
import com.hbm_m.client.render.PersistentUploadStaging;
import com.hbm_m.client.render.RenderFrameLight;
import com.hbm_m.client.render.implementations.MachineAdvancedAssemblerRenderer;
import com.hbm_m.client.render.implementations.MachineAssemblerRenderer;
import com.hbm_m.client.render.implementations.MachineChemicalPlantRenderer;
import com.hbm_m.client.render.implementations.MachineCrystallizerRenderer;
import com.hbm_m.client.render.implementations.MachineHydraulicFrackiningTowerRenderer;
import com.hbm_m.client.render.implementations.MachinePressRenderer;
import com.hbm_m.client.render.implementations.MachineRadarRenderer;
import com.hbm_m.client.render.shader.IrisExtendedShaderAccess;
import com.hbm_m.client.render.shader.IrisRenderBatch;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Instanced / MDI batching for OBJ machine parts on vanilla Forge world render stages.
 *
 * <p>One client <em>render frame</em> = one {@code AFTER_BLOCK_ENTITIES} flush + present.
 * Do not defer draw to {@code Level#getGameTime()} - several render frames share one tick,
 * buffers would fill to the per-part instance cap ({@link ClientRenderFlags#maxInstances()})
 * and machines would strobe (overflow warnings in log).
 *
 * <p>REGRESSION STOP: present here, not {@code AFTER_LEVEL} / {@code RenderTickEvent.END}
 * (dirty GL texture units lead to a white lightmap).
 */

@OnlyIn(Dist.CLIENT)
public final class InstancedRenderFrame {

    private InstancedRenderFrame() {}

    /** {@code AFTER_ENTITIES}: frustum + CPU occlusion cache before BER. */
    public static void onBeforeBlockEntities(Matrix4f projection, Vec3 cameraPos,
                                            @Nullable Frustum blockEntityFrustum) {
        if (projection == null) {
            return;
        }
        if (cameraPos != null) {
            FrameViewState.checkAnchorDrift(cameraPos);
        }
        RenderFrameLight.onFrameStart();
        ClientRenderFlags.onFrameStart();
        // Shadow phase has already run: an unflushed global shadow batch means the
        // mixin did not fire -> automatic fallback to the immediate shadow path.
        com.hbm_m.client.render.IrisShadowBatchCollector.onMainPassFrameStart();
        // Per-frame counters for the F3 ([Nucleus]) section; the overlay draws later in this frame.
        NucleusDebug.onFrameStart();
        com.hbm_m.client.render.debug.NucleusDebugCullOverlay.beginFrame();
        // Event-driven light: invalidate light caches + render-dirty machines in
        // sections whose light changed (CrankShaft LightUpdatedVisualStorage pattern).
        boolean prof = com.hbm_m.client.render.debug.NucleusRenderProfiler.isRecording();
        long profLightT0 = prof ? System.nanoTime() : 0L;
        com.hbm_m.client.render.LightSampleCache.drainLightUpdates(net.minecraft.client.Minecraft.getInstance().level);
        if (profLightT0 != 0L) {
            com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainLightDrainUs((System.nanoTime() - profLightT0) / 1000L);
        }
        // Retained Instance Graph (Milestone 3): drain async handoffs and re-evaluate
        // dirty light. No per-frame sparse GPU flush: the retained graph's global
        // backing buffer was dead VRAM (never bound or drawn) - real rendering
        // streams through spec.syncInstanceRecord -> InstancedStaticPartRenderer,
        // so the sparse queue is an upload no-op.
        long profRigT0 = prof ? System.nanoTime() : 0L;
        com.hbm_m.client.render.retained.RetainedInstanceGraph rig = com.hbm_m.client.render.retained.RetainedInstanceGraph.get();
        rig.drainHandoffQueue();
        if (profRigT0 != 0L) {
            com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainRigDrainUs((System.nanoTime() - profRigT0) / 1000L);
        }
        // Detect Iris pipeline rebuilds before BER so cached ExtendedShader /
        // sampler bindings are not reused with destroyed GlResources.
        IrisExtendedShaderAccess.tickPass();
        MachineChemicalPlantRenderer.clearDeferredFluids();
        MachineCrystallizerRenderer.clearDeferredFluids();
        // Arm high-performance CPU Frustum Culler with camera-relative planes and exact camera position:
        if (cameraPos != null) {
            CpuFrustumCuller.INSTANCE.updateCameraRelative(
                    projection,
                    FrameViewState.viewBasisRotation(),
                    cameraPos
            );
        }

        // Single source of truth: the effective occlusion mode. The legacy
        // enableOcclusionCulling boolean is only a config-load mirror - gating the
        // CPU helper on it left ray-marching enabled (mode=CPU) without frustum
        // capture / cache pruning when the mirror drifted.
        if (ModClothConfig.get().getEffectiveOcclusionCullingMode() == ModClothConfig.OcclusionCullingMode.CPU) {
            OcclusionCullingHelper.onFrameStart();
            OcclusionCullingHelper.captureBlockEntityPassFrustum(blockEntityFrustum);
        } else {
            OcclusionCullingHelper.captureBlockEntityPassFrustum(null);
        }
    }

    /**
     * {@code AFTER_BLOCK_ENTITIES}: flush all instanced batches for this render frame.
     */
    public static void presentAfterBlockEntities(Matrix4f projection, Vec3 cameraPos) {
        if (!RenderSystem.isOnRenderThread() || projection == null) {
            MachineChemicalPlantRenderer.clearDeferredFluids();
            MachineCrystallizerRenderer.clearDeferredFluids();
            return;
        }

        // Per-part VBO BERs open a persistent Iris batch even when instanced batching is off.
        // Must close before outline / hand - not only inside the instanced-flush branch below.
        IrisRenderBatch.closePersistentIfActive();

        try {
            // Instancing is always enabled; forceVanillaImmediatePath is checked inside
            // ClientRenderFlags.useInstancedBatching() by the BERs themselves. MDI is enabled
            // automatically (caps + no shader pack) - see MdiBatchCoordinator.beginFrame.
            RenderFrameLight.ensureLightTextureUpdated();

            boolean prof = com.hbm_m.client.render.debug.NucleusRenderProfiler.isRecording();
            MdiBatchCoordinator coord = MdiBatchCoordinator.beginFrame(projection);
            long profFlushT0 = prof ? System.nanoTime() : 0L;
            flushAllInstanced(projection);
            if (profFlushT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainInstancedFlushUs((System.nanoTime() - profFlushT0) / 1000L);
            }
            // Global-batch Tier-1 flush: after the flat walk above (every main-pass
            // bake flows MachineRenderRegistry.flushAll -> MachineSpec.flush ->
            // MachinePartRenderer.flush -> InstancedStaticPartRenderer.flush ->
            // IrisInstancedBatchRenderer.flushBatchIris -> NucleusGpuBaker.bakeMain),
            // BEFORE the MDI endFrame / fading phase. ONE glMultiDrawElementsIndirect
            // per frame through the pack's own gbuffers program. No-op when nothing
            // baked.
            long profBakeT0 = prof ? System.nanoTime() : 0L;
            com.hbm_m.client.render.NucleusGpuBaker.presentMainBatch(projection);
            if (profBakeT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainBakeTotalUs((System.nanoTime() - profBakeT0) / 1000L);
            }
            com.hbm_m.client.render.NucleusGpuBaker.tickFrameCleanup();
            if (coord != null) {
                long profMdiT0 = prof ? System.nanoTime() : 0L;
                coord.endFrame();
                if (profMdiT0 != 0L) {
                    com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainMdiUs((System.nanoTime() - profMdiT0) / 1000L);
                }
            }

            // Phase 2: fading instances of direct (non-MDI) paths (GPU-bones chain parts
            // of assembler machines, DoorRenderer, MDI fallback) - strictly AFTER the
            // MDI multi-draw, so translucent geometry does not write depth before
            // opaque machines (depth-reject "hole in chunk" artifact).
            long profFadeT0 = prof ? System.nanoTime() : 0L;
            flushAllInstancedFading(projection);
            if (profFadeT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainFadingUs((System.nanoTime() - profFadeT0) / 1000L);
            }

            // Pass 2 (Continuous Far LOD): render distant/unloaded machines directly through
            // Nucleus in high-precision far depth while still inside AFTER_BLOCK_ENTITIES
            // (before translucent/water/weather and Iris deferred passes). No-op without DH/Voxy.
            if (com.hbm_m.world.lod.MachineLod.ENABLED) {
                com.hbm_m.client.render.lod.NucleusFarLodPass.presentAfterBlockEntities(projection, cameraPos);
            }

            // All span uploads of this frame went to the staging ring - place a fence
            // guarding reuse of the range by the next frame.
            // Only fence the staging ring if something actually instantiated and used it;
            // calling getOrCreate() here allocated 32 MB of dead VRAM when GpuSpanUploader
            // uses glBufferSubData.
            PersistentUploadStaging staging = PersistentUploadStaging.peekOrNull();
            if (staging != null) {
                staging.endFrame();
            }

            MdiRenderFrameGate.advanceAfterPresent();

            // NO useInstancedBatching guard here: even with instancing disabled the
            // non-instanced path (SingleMeshVboRenderer.render / renderSingle) still goes
            // through LightSampleCache. Without the currentFrame increment, the
            // lastFrame == currentFrame condition stays true forever - machine light
            // freezes at the first sample, and the fast-path lastQueriedBE slot keeps a
            // strong reference to the last BlockEntity (pinning the whole Level after
            // leaving a world).
            LightSampleCache.onFrameStart();

            // After the instanced flush (or with batching disabled): depth contains all BER parts.
            // Chemplant/Crystallizer are deferred: drawn here, in AFTER_BLOCK_ENTITIES,
            // after closePersistentIfActive and the instanced flush, inside the IrisPhaseGuard
            // BLOCK_ENTITIES phase (see MachineChemicalPlantRenderer.presentDeferredFluids).
            long profFluidT0 = prof ? System.nanoTime() : 0L;
            MachineChemicalPlantRenderer.presentDeferredFluids();
            MachineCrystallizerRenderer.presentDeferredFluids();
            if (profFluidT0 != 0L) {
                com.hbm_m.client.render.debug.NucleusRenderProfiler.recordMainDeferredFluidsUs((System.nanoTime() - profFluidT0) / 1000L);
            }
        } catch (Throwable t) {
            MainRegistry.LOGGER.error("[HBM-M] instanced present failed", t);
            com.hbm_m.client.render.HardwareTierManager.triggerRuntimeDegradation("InstancedRenderFrame.presentAfterBlockEntities", t);
            // Safety after the exception: drop any bake-collect entries that never
            // reached their flush (their pool ranges may be re-laid-out next frame),
            // fence the staging copies already submitted
            // (otherwise the next frame may overwrite an unfinished range) and
            // invalidate the camera cache (serial did not grow - without the reset the
            // next frame would reuse a stale view matrix).
            PersistentUploadStaging staging = PersistentUploadStaging.peekOrNull();
            if (staging != null) {
                staging.endFrame();
            }
            FrameViewState.invalidate();
            MdiBatchCoordinator.discardActiveSessionNoDispatch();
            // The comment above promised this and it never happened: entries
            // collected before the throw survived into the next frame, whose flush
            // then appended the same caches AGAIN - duplicate draw commands in one
            // glMultiDrawElementsIndirect (z-fighting/flicker) and unbounded
            // PENDING_MAIN growth when the throw repeated every frame.
            com.hbm_m.client.render.NucleusGpuBaker.discardPendingBatches();
            MachineChemicalPlantRenderer.clearDeferredFluids();
            MachineCrystallizerRenderer.clearDeferredFluids();
        }
    }

    /** {@code AFTER_LEVEL}: Iris persistent batch cleanup and debug overlay. */
    public static void onRenderSliceEnd() {
        com.hbm_m.client.render.NucleusGpuBaker.renderDebugCulledOverlay(null);
        com.hbm_m.client.render.debug.NucleusDebugCullOverlay.captureEndOfLevel();
        IrisRenderBatch.closePersistentIfActive();
    }

    /** @deprecated use {@link #onBeforeBlockEntities} */
    @Deprecated
    public static void onBeforeBlockEntitySlices(Matrix4f projection, Vec3 cameraPos,
                                                 @Nullable Frustum blockEntityFrustum) {
        onBeforeBlockEntities(projection, cameraPos, blockEntityFrustum);
    }

    /** @deprecated use {@link #presentAfterBlockEntities} */
    @Deprecated
    public static void accumulateSliceInstances(Matrix4f projection, Vec3 cameraPos) {
        presentAfterBlockEntities(projection, cameraPos);
    }

    /** @deprecated use {@link #onBeforeBlockEntities} */
    @Deprecated
    public static void onRenderFrameBegin(float partialTick, Matrix4f projection, Vec3 cameraPos) {
        onBeforeBlockEntities(projection, cameraPos, null);
    }

    /** @deprecated use {@link #onRenderSliceEnd} */
    @Deprecated
    public static void flushDeferredPresent(Matrix4f projection, Vec3 cameraPos) {
        onRenderSliceEnd();
    }

    public static void flushPendingNow(Matrix4f projection, Vec3 cameraPos) {
        presentAfterBlockEntities(projection, cameraPos);
    }

    private static void flushAllInstanced(Matrix4f projection) {
        // Factory machines (machine/) - single registry instead of N hardcoded flushInstancedBatches.
        com.hbm_m.client.render.machine.MachineRenderRegistry.flushAll(projection);
    }

    /**
     * Phase 2 of the flush: fading instances of direct (non-MDI) paths. Frame invariant:
     * "opaque of all paths -> fading MDI (inside the multi-draw) -> fading of direct paths".
     */
    private static void flushAllInstancedFading(Matrix4f projection) {
        com.hbm_m.client.render.machine.MachineRenderRegistry.flushAllFading(projection);
    }

    public static void clear() {
        MdiRenderFrameGate.reset();
        InstancedRenderStats.clear();
        NucleusDebug.onFrameStart();
        MdiBatchCoordinator.discardActiveSessionNoDispatch();
        MdiBatchCoordinator.clearCachedRedraw();
    }
}

package com.hbm_m.client.render.lod;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.hbm_m.client.render.FrameViewState;
import com.hbm_m.client.render.NucleusDispatcherBypass;
import com.hbm_m.client.render.far.FarTerrainBackend;
import com.hbm_m.client.render.far.FarTerrainBackends;
import com.hbm_m.client.render.machine.MachineBer;
import com.hbm_m.client.render.machine.MachineRenderRegistry;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.world.lod.MachineLodPacking;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
//? if <26.1 {
import com.mojang.blaze3d.vertex.VertexBuffer;
//?}
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Nucleus Pass 2 (Continuous Far LOD Pass) executed directly inside
 * {@code InstancedRenderFrame.presentAfterBlockEntities} — immediately after Pass 1 (near)
 * and BEFORE translucent terrain, water, glass, weather, and Iris deferred/composite passes.
 *
 * <ul>
 *   <li><strong>Zero popping / 100% seamless</strong>: skips a machine if and only if
 *       {@link NucleusDispatcherBypass#wasCollectedThisFrame(long)} is {@code true}.</li>
 *   <li><strong>LOD1 ({@code detailLevel == 0})</strong>: feeds detached proxy {@link BlockEntity}s
 *       straight into Nucleus ({@link MachineBer#collectFarLod} -> {@code farInstanced} ->
 *       {@code block_lit_instanced} on vanilla / {@code IrisCompanionMesh} + pack's own
 *       {@code ExtendedShader} under Iris/Oculus) — 100% identical geometry, UVs, {@code Frame}
 *       property, assembler cogs/arms, and shaderpack lighting as up close.</li>
 *   <li><strong>LOD2/LOD3 ({@code detailLevel >= 1})</strong>: draws cached per-region 256x256
 *       voxelized VBOs (1 draw call per region) synchronized with DH/Voxy {@code 2x2}/{@code 4x4+}
 *       terrain cubes and camera zoom ({@code proj.m11()}).</li>
 *   <li><strong>High-precision depth</strong>: uses {@link FarLodDepthScope} ({@code near=4..16},
 *       {@code far=max(4096, dhFar*1.15)}) eliminating z-fighting and merging far machine depths
 *       into DH/Iris under shaderpacks.</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class NucleusFarLodPass {

    private static final float MIN_SCREEN_PIXELS = 1.5F;

    private static final LongOpenHashSet FAR_ACTIVE_KEYS = new LongOpenHashSet(256);
    private static final PoseStack POSE_SCRATCH = new PoseStack();
    private static final Matrix3f NORMAL_SCRATCH = new Matrix3f();
    private static final Matrix4f REGION_MV_SCRATCH = new Matrix4f();
    private static final List<RegionDraw> REGION_DRAWS_SCRATCH = new ArrayList<>(32);

    private static @Nullable BlockEntity activeProxyBe = null;

    private record RegionDraw(MachineLodClientRegistry.RegionView region, int tier) {}

    private NucleusFarLodPass() {}

    /** True while Nucleus is collecting {@code be} as a detached far-LOD proxy. */
    public static boolean isLodProxy(@Nullable BlockEntity be) {
        return be != null && be == activeProxyBe;
    }

    /** Used by far-LOD {@code InstancedStaticPartRenderer} instances to self-heal stale slots. */
    public static boolean isFarPositionActive(long posKey) {
        return FAR_ACTIVE_KEYS.contains(posKey);
    }

    public static void clear() {
        FAR_ACTIVE_KEYS.clear();
        activeProxyBe = null;
    }

    /**
     * Runs Nucleus Pass 2 right inside {@code AFTER_BLOCK_ENTITIES} (still in opaque G-buffer
     * phase under Iris, before translucent/weather/deferred). No-op when no LOD provider is active.
     */
    public static void presentAfterBlockEntities(Matrix4f vanillaProjection, @Nullable Vec3 cameraPos) {
        //? if <26.1 {
        if (!FarTerrainBackends.machineLodEnabled()) return;
        if (vanillaProjection == null || cameraPos == null) return;
        if (ShaderCompatibilityDetector.isRenderingShadowPass()) return;
        if (!MachineLodClientRegistry.hasAnyEntries()) {
            FAR_ACTIVE_KEYS.clear();
            return;
        }
        FarTerrainBackend backend = FarTerrainBackends.active();
        if (backend == null) {
            FAR_ACTIVE_KEYS.clear();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        ResourceLocation dim = level.dimension().location();
        double maxDist = Math.min(8192.0, Math.max(2048.0, backend.farPlane()));
        List<MachineLodClientRegistry.RegionView> regions = MachineLodClientRegistry.snapshotVisibleRegions(
                dim, cameraPos.x, cameraPos.z, maxDist);
        if (regions.isEmpty()) {
            FAR_ACTIVE_KEYS.clear();
            return;
        }

        float m11 = Math.max(0.1F, vanillaProjection.m11());
        double baseFovDeg = Math.max(30.0, Math.min(110.0, mc.options.fov().get()));
        float normalM11 = 1.0F / (float) Math.tan(Math.toRadians(baseFovDeg * 0.5));
        float zoomFactor = Math.max(1.0F, m11 / normalM11);
        float halfViewportH = mc.getWindow().getHeight() * 0.5F;
        double maxDistSq = maxDist * maxDist;

        FAR_ACTIVE_KEYS.clear();
        REGION_DRAWS_SCRATCH.clear();

        boolean irisActive = ShaderCompatibilityDetector.isExternalShaderActive();
        double voxelMinDist = backend.splitDistanceBlocks() + 32.0;
        Matrix4f levelBasis = FrameViewState.levelBasis();
        MultiBufferSource buffers = mc.renderBuffers().bufferSource();
        int lod1Collected = 0;

        // 1. Collect LOD1 machines directly into Nucleus farInstanced buffers + queue LOD2/LOD3 regions
        for (int r = 0, rn = regions.size(); r < rn; r++) {
            MachineLodClientRegistry.RegionView region = regions.get(r);
            double nearestDist = nearestRegionDistance(region.regionKey(), cameraPos.x, cameraPos.z);
            int regionDetail = backend.detailLevelAt(nearestDist / zoomFactor);
            if (!irisActive && regionDetail >= 1 && nearestDist > voxelMinDist) {
                REGION_DRAWS_SCRATCH.add(new RegionDraw(region, regionDetail == 1 ? 1 : 2));
                continue;
            }

            List<MachineLodClientRegistry.ClientEntry> entries = region.entries();
            for (int i = 0, n = entries.size(); i < n; i++) {
                MachineLodClientRegistry.ClientEntry e = entries.get(i);
                // Loaded chunks are owned by Pass 1 (vanilla/Nucleus BER). Never render a far-LOD
                // proxy inside an already-loaded chunk (prevents ghost/duplicate machines on
                // Flashback timeline seeks, block overrides, or stale DH chunk callbacks).
                if (level.getChunkSource().hasChunk(e.x() >> 4, e.z() >> 4)) {
                    continue;
                }
                // 100% seamless handoff: skip machines that Pass 1 actually collected this frame.
                if (NucleusDispatcherBypass.wasCollectedThisFrame(e.posKey())) {
                    continue;
                }

                double dx = (e.x() + 0.5) - cameraPos.x;
                double dy = (e.y() + 0.5) - cameraPos.y;
                double dz = (e.z() + 0.5) - cameraPos.z;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq > maxDistSq || distSq < 4.0) continue;

                double dist = Math.sqrt(distSq);
                float radius = MachineLodAssetBake.getBoundingRadius(e.state());
                float screenPx = (float) ((radius / dist) * m11 * halfViewportH);
                if (screenPx < MIN_SCREEN_PIXELS) continue;

                BlockEntity proxyBe = e.getOrCreateProxyBe(level);
                if (proxyBe == null) continue;

                MachineBer<?> ber = NucleusDispatcherBypass.getOrResolveBer(proxyBe);
                if (ber == null) continue;

                POSE_SCRATCH.last().pose().set(levelBasis);
                NORMAL_SCRATCH.set(levelBasis);
                POSE_SCRATCH.last().normal().set(NORMAL_SCRATCH);
                POSE_SCRATCH.translate(
                        (float) (e.x() - cameraPos.x),
                        (float) (e.y() - cameraPos.y),
                        (float) (e.z() - cameraPos.z));

                activeProxyBe = proxyBe;
                try {
                    ber.collectFarLod(proxyBe, POSE_SCRATCH, buffers, e.skyLight());
                    FAR_ACTIVE_KEYS.add(e.posKey());
                    lod1Collected++;
                } catch (Throwable ignored) {
                } finally {
                    activeProxyBe = null;
                }
            }
        }

        if (lod1Collected == 0 && REGION_DRAWS_SCRATCH.isEmpty()) {
            return;
        }

        // 2. Open high-precision far depth scope and flush Nucleus Pass 2 + voxelized LOD2/LOD3 regions
        float farNear = FarLodDepthScope.computeFarNear(backend);
        float farFar = FarLodDepthScope.computeFarFar(backend);
        Matrix4f farProj = FarLodDepthScope.buildFarProjection(vanillaProjection, farNear, farFar);

        boolean depthActive = FarLodDepthScope.begin(backend, vanillaProjection, farNear, farFar);
        if (!depthActive) {
            return;
        }

        Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        var prevSort = RenderSystem.getVertexSorting();
        try {
            RenderSystem.setProjectionMatrix(farProj, prevSort);

            // Flush all LOD1 Nucleus far-instanced parts (both Vanilla block_lit_instanced AND Iris ExtendedShader!)
            if (lod1Collected > 0) {
                MachineRenderRegistry.flushAllFarLod(farProj);
            }

            // Draw LOD2/LOD3 voxelized 256x256 regions (1 draw call per region; skip under Iris until G-buffer shader is wired)
            if (!REGION_DRAWS_SCRATCH.isEmpty() && !ShaderCompatibilityDetector.isExternalShaderActive()) {
                drawVoxelRegions(dim, cameraPos, farProj);
            }
        } finally {
            RenderSystem.setProjectionMatrix(prevProj, prevSort);
            FarLodDepthScope.end();
        }
        //?}
    }

    //? if <26.1 {
    private static void drawVoxelRegions(ResourceLocation dim, Vec3 cameraPos, Matrix4f farProj) {
        ShaderInstance colorShader = GameRenderer.getPositionColorShader();
        if (colorShader == null) return;
        Matrix4f viewRot = FrameViewState.viewBasisRotation();
        boolean bound = false;
        try {
            for (int i = 0, n = REGION_DRAWS_SCRATCH.size(); i < n; i++) {
                RegionDraw rd = REGION_DRAWS_SCRATCH.get(i);
                VertexBuffer vbo = MachineLodGpuCache.getOrBuildRegionVbo(dim, rd.region(), rd.tier());
                if (vbo == null) continue;
                if (!bound) {
                    RenderSystem.enableDepthTest();
                    RenderSystem.depthMask(true);
                    RenderSystem.disableBlend();
                    RenderSystem.enableCull();
                    bound = true;
                }
                int originX = MachineLodPacking.regionX(rd.region().regionKey()) << MachineLodPacking.REGION_SHIFT;
                int originZ = MachineLodPacking.regionZ(rd.region().regionKey()) << MachineLodPacking.REGION_SHIFT;
                REGION_MV_SCRATCH.set(viewRot);
                REGION_MV_SCRATCH.translate(
                        (float) (originX - cameraPos.x),
                        (float) (-cameraPos.y),
                        (float) (originZ - cameraPos.z));
                vbo.bind();
                vbo.drawWithShader(REGION_MV_SCRATCH, farProj, colorShader);
            }
        } finally {
            if (bound) {
                VertexBuffer.unbind();
            }
        }
    }
    //?}

    private static double nearestRegionDistance(long regionKey, double camX, double camZ) {
        double minX = MachineLodPacking.regionX(regionKey) << MachineLodPacking.REGION_SHIFT;
        double minZ = MachineLodPacking.regionZ(regionKey) << MachineLodPacking.REGION_SHIFT;
        double maxX = minX + MachineLodPacking.REGION_SIZE;
        double maxZ = minZ + MachineLodPacking.REGION_SIZE;
        double dx = camX < minX ? (minX - camX) : (camX > maxX ? (camX - maxX) : 0.0);
        double dz = camZ < minZ ? (minZ - camZ) : (camZ > maxZ ? (camZ - maxZ) : 0.0);
        return Math.sqrt(dx * dx + dz * dz);
    }
}

package com.hbm_m.client.render.entity;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;

import com.hbm_m.client.model.nmesh.NMeshData;
import com.hbm_m.client.model.nmesh.NMeshLoader;
import com.hbm_m.client.model.nmesh.NMeshPartBakedModel;
import com.hbm_m.client.render.PartGeometry;
import com.hbm_m.client.render.InstancedGlCompat;
import com.hbm_m.client.render.NucleusDebug;
import com.hbm_m.client.render.shader.ShaderCompatibilityDetector;
import com.hbm_m.compat.simulated.DiagramRenderCompat;
import com.hbm_m.config.ModClothConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.hbm_m.client.render.SingleMeshVboRenderer;
import com.hbm_m.client.render.cache.RenderCacheManager;
import com.hbm_m.client.render.weapon.WeaponPartVboRenderer;
import com.hbm_m.client.weapon.GunGL;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Nucleus GPU VBO renderer for standalone-textured entity sub-parts.
 * <p>Lazily loads {@link WeaponPartVboRenderer} with normalized [0, 1] UVs and rebuilds
 * cleanly after {@link RenderCacheManager} invalidations (resource reload / world exit).
 */
public final class NucleusEntityPartVbo {

    private record PartKey(ResourceLocation objLoc, String partName) {}

    // Each BRDM submits each part at most once. Keep the two arrays in weapon_lit.vsh in sync.
    private static final int CAPACITY = 40;
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Map<PartKey, NucleusEntityPartVbo> PART_CACHE = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Map<WeaponPartVboRenderer, Group>> GROUPS = new LinkedHashMap<>();
    private static boolean collecting, queued, gunGlPushed;
    private static int vehicles;

    static {
        RenderCacheManager.register(reason -> {
            for (NucleusEntityPartVbo part : PART_CACHE.values()) {
                part.invalidate();
            }
            GROUPS.clear();
            collecting = queued = gunGlPushed = false;
            vehicles = 0;
        });
    }

    private static final class Group {
        final FloatBuffer views = BufferUtils.createFloatBuffer(CAPACITY * 16);
        final FloatBuffer lights = BufferUtils.createFloatBuffer(CAPACITY * 2);
        long vehicleMask;

        void add(PoseStack pose, int light) {
            VIEW.set(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()).get(views);
            // JOML writes at the current position without advancing it.
            views.position(views.position() + 16);
            lights.put((Math.min(240, light & 65535) + 8F) / 256F);
            lights.put((Math.min(240, light >>> 16) + 8F) / 256F);
            vehicleMask |= 1L << vehicles;
        }

        void clear() {
            views.clear();
            lights.clear();
            vehicleMask = 0;
        }
    }

    public static void beginEntities() {
        if (DiagramRenderCompat.isRenderingDiagram() || ShaderCompatibilityDetector.isRenderingShadowPass()) return;
        if (vehicles != 0) discardGroups();
        collecting = ModClothConfig.useInstancedBatching() && !ShaderCompatibilityDetector.isExternalShaderActive()
                && InstancedGlCompat.supportsInstancedAttributeDivisor() && WeaponPartVboRenderer.supportsEntityBatch();
    }

    public static void beginBrdm2() {
        beginBrdm2(true);
    }

    public static void beginBrdm2(boolean allowBatch) {
        if (com.hbm_m.client.render.shader.RawThermalVision.isCollectingEntities()) return;
        queued = allowBatch && collecting && !ShaderCompatibilityDetector.isRenderingShadowPass()
                && !DiagramRenderCompat.isRenderingDiagram();
        if (!queued) {
            GunGL.pushAttrib();
            GunGL.disableBlend();
            GunGL.enableCull();
            GunGL.depthMask(true);
            GunGL.enableLighting();
            GunGL.fullbright(false);
            GunGL.setGuiLighting(false);
            gunGlPushed = true;
        }
    }

    public static void finishEntities() {
        if (!collecting || ShaderCompatibilityDetector.isRenderingShadowPass() || DiagramRenderCompat.isRenderingDiagram()) return;
        collecting = false;
        if (vehicles > 0) flushGroups();
    }

    private static void discardGroups() {
        for (var parts : GROUPS.values()) {
            for (Group group : parts.values()) group.clear();
        }
        vehicles = 0;
    }

    private static void flushGroups() {
        int calls = 0, instances = 0;
        long rendered = 0;
        WeaponPartVboRenderer.endWeaponBatch();
        try {
            for (var skin : GROUPS.entrySet()) {
                for (var part : skin.getValue().entrySet()) {
                    Group group = part.getValue();
                    if (group.vehicleMask == 0) continue;
                    if (part.getKey().drawEntityBatch(skin.getKey(), group.views.flip(), group.lights.flip())) {
                        calls++;
                        instances += group.views.remaining() / 16;
                        rendered |= group.vehicleMask;
                    }
                }
            }
            NucleusDebug.recordBrdm2(Long.bitCount(rendered), calls, instances);
        } finally {
            discardGroups();
            WeaponPartVboRenderer.endWeaponBatch();
        }
    }

    private final ResourceLocation objLoc;
    private final String partName;
    @Nullable
    private WeaponPartVboRenderer renderer;
    private boolean loadFailed;

    private NucleusEntityPartVbo(ResourceLocation objLoc, String partName) {
        this.objLoc = objLoc;
        this.partName = partName;
    }

    public static NucleusEntityPartVbo loadPart(ResourceLocation objLoc, String partName) {
        return PART_CACHE.computeIfAbsent(new PartKey(objLoc, partName),
                k -> new NucleusEntityPartVbo(k.objLoc(), k.partName()));
    }

    private List<NMeshData.SubMesh> subMeshes;

    private void invalidate() {
        WeaponPartVboRenderer r = this.renderer;
        this.renderer = null;
        this.subMeshes = null;
        this.loadFailed = false;
        if (r != null) {
            r.cleanup();
        }
    }

    private boolean ensureSubMeshes() {
        if (this.subMeshes != null) {
            return true;
        }
        if (this.loadFailed) {
            return false;
        }
        NMeshData nmesh = NMeshLoader.load(this.objLoc);
        if (nmesh == null) {
            this.loadFailed = true;
            return false;
        }
        List<NMeshData.SubMesh> list = nmesh.getSubMeshesForPart(this.partName);
        if (list.isEmpty()) {
            this.loadFailed = true;
            return false;
        }
        this.subMeshes = list;
        return true;
    }

    @Nullable
    private WeaponPartVboRenderer ensureLoaded() {
        if (this.renderer != null) {
            return this.renderer;
        }
        if (!ensureSubMeshes()) {
            return null;
        }
        List<NMeshPartBakedModel.BoundSubMesh> bound = new ArrayList<>(this.subMeshes.size());
        for (NMeshData.SubMesh sm : this.subMeshes) {
            bound.add(new NMeshPartBakedModel.BoundSubMesh(sm, null));
        }
        NMeshPartBakedModel baked = new NMeshPartBakedModel(
                bound, true, Transformation.identity(), ItemTransforms.NO_TRANSFORMS);
        SingleMeshVboRenderer.VboData vbo = PartGeometry.compileStandalone(baked, this.partName).toVboData(this.partName);
        if (vbo == null) {
            this.loadFailed = true;
            return null;
        }
        this.renderer = new WeaponPartVboRenderer(vbo, null, baked);
        return this.renderer;
    }

    public boolean render(PoseStack pose, ResourceLocation texture, int packedLight, MultiBufferSource buffers) {
        if (com.hbm_m.client.render.shader.RawThermalVision.isCollectingEntities()) {
            if (ensureSubMeshes()) {
                com.hbm_m.client.render.shader.RawThermalVision.emitSubMeshes(pose, texture, this.subMeshes);
                return true;
            }
            return false;
        }
        WeaponPartVboRenderer r = ensureLoaded();
        if (r == null) {
            return false;
        }
        if (queued) {
            GROUPS.computeIfAbsent(texture, key -> new LinkedHashMap<>())
                    .computeIfAbsent(r, key -> new Group()).add(pose, packedLight);
            return true;
        }
        return r.renderPart(pose, texture, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void endBrdm2(int parts) {
        if (com.hbm_m.client.render.shader.RawThermalVision.isCollectingEntities()) return;
        if (queued) {
            queued = false;
            if (parts > 0 && ++vehicles == CAPACITY) flushGroups();
        } else {
            try {
                WeaponPartVboRenderer.endWeaponBatch();
                NucleusDebug.recordBrdm2(1, parts, 0);
            } finally {
                if (gunGlPushed) {
                    gunGlPushed = false;
                    GunGL.popAttrib();
                }
            }
        }
    }
}

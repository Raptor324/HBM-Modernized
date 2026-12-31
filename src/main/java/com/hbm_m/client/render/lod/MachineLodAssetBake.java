package com.hbm_m.client.render.lod;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import com.hbm_m.client.model.AbstractMultipartBakedModel;
import com.hbm_m.client.model.nmesh.NMeshData;
import com.hbm_m.client.model.nmesh.NMeshPartBakedModel;
import com.hbm_m.client.render.far.FarTerrainBackends;
import com.hbm_m.client.render.machine.MachineRenderRegistry;
import com.hbm_m.client.render.machine.MachineSpec;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Lazily bakes far-horizon voxelized {@code LOD2} (1.0m) / {@code LOD3} (2.0m) meshes
 * and bounding radii keyed by {@link BlockState} (respecting {@code FRAME} and {@link MachineSpec}
 * part lists).
 *
 * <p><strong>Strictly gated by {@link FarTerrainBackends#machineLodEnabled()}</strong>:
 * when neither Distant Horizons nor Voxy is installed, this baker never executes.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class MachineLodAssetBake {

    private static final int PALETTE_SIZE = 5;
    private static final int MAX_VOXEL_DIM = 48;

    private static final Map<BlockState, MachineLodModel> CACHE = new ConcurrentHashMap<>();
    private static final MachineLodModel EMPTY_SENTINEL = new MachineLodModel(0.5F, null, null);

    private MachineLodAssetBake() {}

    public static void clear() {
        CACHE.clear();
        MachineLodGpuCache.clear();
    }

    /** Fast bounding radius lookup for FOV/zoom screen-space culling. */
    public static float getBoundingRadius(BlockState state) {
        if (state == null) return 2.0F;
        MachineLodModel cached = CACHE.get(state);
        if (cached != null) return cached.boundingRadius;
        Block block = state.getBlock();
        if (block instanceof IMultiblockController ctrl) {
            MultiblockStructureHelper helper = ctrl.getStructureHelper();
            if (helper != null) {
                AABB bb = helper.getLocalRenderBoundingBox(Direction.NORTH);
                if (bb != null) {
                    float dx = (float) (bb.maxX - bb.minX);
                    float dy = (float) (bb.maxY - bb.minY);
                    float dz = (float) (bb.maxZ - bb.minZ);
                    return Math.max(1.0F, 0.5F * (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
                }
            }
        }
        return 2.5F;
    }

    @Nullable
    public static MachineLodModel getOrBake(BlockState state) {
        if (state == null || !FarTerrainBackends.machineLodEnabled()) return null;
        MachineLodModel cached = CACHE.get(state);
        if (cached != null) {
            return cached == EMPTY_SENTINEL ? null : cached;
        }
        MachineLodModel built = bakeForState(state);
        CACHE.put(state, built != null ? built : EMPTY_SENTINEL);
        return built;
    }

    @Nullable
    private static MachineLodModel bakeForState(BlockState state) {
        List<NMeshPartBakedModel> nmeshParts = collectNMeshParts(state);
        if (!nmeshParts.isEmpty()) {
            MachineLodModel model = bakeFromNMeshParts(nmeshParts);
            if (model != null && !model.isEmpty()) {
                return model;
            }
        }
        MachineLodModel fromQuads = bakeFromBakedQuads(state);
        if (fromQuads != null && !fromQuads.isEmpty()) {
            return fromQuads;
        }
        Block block = state.getBlock();
        if (block instanceof IMultiblockController ctrl) {
            MultiblockStructureHelper helper = ctrl.getStructureHelper();
            if (helper != null) {
                AABB bb = helper.getLocalRenderBoundingBox(Direction.NORTH);
                if (bb != null) {
                    return bakeSingleBoxFallback(bb, 0xFF7B8086);
                }
            }
        }
        return null;
    }

    private static List<NMeshPartBakedModel> collectNMeshParts(BlockState state) {
        List<NMeshPartBakedModel> out = new ArrayList<>();
        //? if <26.1 {
        try {
            // Use default north orientation so MachineLodGpuCache rotates cleanly per instance facing.
            BlockState baseState = state.getBlock().defaultBlockState();
            BakedModel root = Minecraft.getInstance().getBlockRenderer().getBlockModel(baseState);
            Set<BakedModel> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            Set<String> allowedParts = findAllowedPartNames(state);
            Set<String> hiddenParts = findHiddenPartNames(state);
            collectRecursive(root, visited, allowedParts, hiddenParts, out);
        } catch (Throwable ignored) {}
        //?}
        return out;
    }

    //? if <26.1 {
    /** Returns the explicit MachineSpec part names if this block is managed by Nucleus (null = allow all). */
    @Nullable
    private static Set<String> findAllowedPartNames(BlockState state) {
        try {
            for (MachineSpec<?> spec : MachineRenderRegistry.specs()) {
                if (spec.type() == null || !spec.type().isValid(state)) continue;
                Set<String> allowed = new HashSet<>();
                for (MachineSpec.PartDef<?> p : spec.parts()) {
                    if (p.modelPartName() != null) allowed.add(p.modelPartName());
                    if (p.name() != null) allowed.add(p.name());
                }
                return allowed.isEmpty() ? null : allowed;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static Set<String> findHiddenPartNames(BlockState state) {
        Set<String> hidden = new HashSet<>();
        boolean frameEnabled = isFramePropertyTrue(state);
        if (!frameEnabled) {
            hidden.add("Frame");
        }
        try {
            for (MachineSpec<?> spec : MachineRenderRegistry.specs()) {
                if (spec.type() == null || !spec.type().isValid(state)) continue;
                for (MachineSpec.PartDef<?> p : spec.parts()) {
                    if (p.visibilityPredicate() != null) {
                        boolean isFramePart = "Frame".equals(p.name()) || "Frame".equals(p.modelPartName());
                        if (!isFramePart || !frameEnabled) {
                            if (p.modelPartName() != null) hidden.add(p.modelPartName());
                            if (p.name() != null) hidden.add(p.name());
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return hidden;
    }

    private static boolean isFramePropertyTrue(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            if ("frame".equals(p.getName()) && p instanceof BooleanProperty bp) {
                return Boolean.TRUE.equals(state.getValue(bp));
            }
        }
        return false;
    }

    private static void collectRecursive(@Nullable BakedModel model, Set<BakedModel> visited,
                                         @Nullable Set<String> allowedParts, Set<String> hiddenParts,
                                         List<NMeshPartBakedModel> out) {
        if (model == null || !visited.add(model)) return;
        if (model instanceof NMeshPartBakedModel nm) {
            out.add(nm);
            return;
        }
        if (model instanceof AbstractMultipartBakedModel mp) {
            for (Map.Entry<String, BakedModel> entry : mp.getPartModels().entrySet()) {
                String k = entry.getKey();
                if (hiddenParts.contains(k)) continue;
                if (allowedParts != null && !allowedParts.contains(k)) continue;
                collectRecursive(entry.getValue(), visited, null, hiddenParts, out);
            }
            return;
        }
        Class<?> cls = model.getClass();
        while (cls != null && cls != Object.class) {
            for (Field f : cls.getDeclaredFields()) {
                String fname = f.getName();
                if (fname.equals("children") || fname.equals("originalModel") || fname.equals("wrapped")) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(model);
                        if (val instanceof BakedModel child) {
                            collectRecursive(child, visited, allowedParts, hiddenParts, out);
                        } else if (val instanceof Map<?, ?> map) {
                            for (Map.Entry<?, ?> entry : map.entrySet()) {
                                if (entry.getKey() instanceof String k && hiddenParts.contains(k)) continue;
                                if (entry.getValue() instanceof BakedModel child) {
                                    collectRecursive(child, visited, allowedParts, hiddenParts, out);
                                }
                            }
                        } else if (val instanceof Iterable<?> it) {
                            for (Object v : it) {
                                if (v instanceof BakedModel child) {
                                    collectRecursive(child, visited, allowedParts, hiddenParts, out);
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            }
            cls = cls.getSuperclass();
        }
    }
    //?}

    @Nullable
    private static MachineLodModel bakeFromBakedQuads(BlockState state) {
        //? if <26.1 {
        try {
            BlockState baseState = state.getBlock().defaultBlockState();
            BakedModel root = Minecraft.getInstance().getBlockRenderer().getBlockModel(baseState);
            if (root == null) return null;
            RandomSource rand = RandomSource.create(42L);
            List<BakedQuad> quads = new ArrayList<>();
            for (Direction d : Direction.values()) {
                quads.addAll(root.getQuads(baseState, d, rand));
            }
            quads.addAll(root.getQuads(baseState, null, rand));
            if (quads.isEmpty()) return null;

            int triCount = quads.size() * 2;
            float[] triPos = new float[triCount * 9];
            int[] triRawRgb = new int[triCount];
            Map<ResourceLocation, NativeImage> loadedImages = new HashMap<>();

            float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
            int tc = 0;

            try {
                for (BakedQuad q : quads) {
                    int[] v = q.getVertices();
                    if (v == null || v.length < 32) continue;
                    int stride = v.length / 4;
                    float x0 = Float.intBitsToFloat(v[0]), y0 = Float.intBitsToFloat(v[1]), z0 = Float.intBitsToFloat(v[2]);
                    float u0 = Float.intBitsToFloat(v[4]), v0 = Float.intBitsToFloat(v[5]);
                    float x1 = Float.intBitsToFloat(v[stride]), y1 = Float.intBitsToFloat(v[stride + 1]), z1 = Float.intBitsToFloat(v[stride + 2]);
                    float u1 = Float.intBitsToFloat(v[stride + 4]), v1 = Float.intBitsToFloat(v[stride + 5]);
                    float x2 = Float.intBitsToFloat(v[stride * 2]), y2 = Float.intBitsToFloat(v[stride * 2 + 1]), z2 = Float.intBitsToFloat(v[stride * 2 + 2]);
                    float u2 = Float.intBitsToFloat(v[stride * 2 + 4]), v2 = Float.intBitsToFloat(v[stride * 2 + 5]);
                    float x3 = Float.intBitsToFloat(v[stride * 3]), y3 = Float.intBitsToFloat(v[stride * 3 + 1]), z3 = Float.intBitsToFloat(v[stride * 3 + 2]);
                    float u3 = Float.intBitsToFloat(v[stride * 3 + 4]), v3 = Float.intBitsToFloat(v[stride * 3 + 5]);

                    minX = Math.min(minX, Math.min(Math.min(x0, x1), Math.min(x2, x3)));
                    minY = Math.min(minY, Math.min(Math.min(y0, y1), Math.min(y2, y3)));
                    minZ = Math.min(minZ, Math.min(Math.min(z0, z1), Math.min(z2, z3)));
                    maxX = Math.max(maxX, Math.max(Math.max(x0, x1), Math.max(x2, x3)));
                    maxY = Math.max(maxY, Math.max(Math.max(y0, y1), Math.max(y2, y3)));
                    maxZ = Math.max(maxZ, Math.max(Math.max(z0, z1), Math.max(z2, z3)));

                    TextureAtlasSprite sp = q.getSprite();
                    NativeImage img = loadSpriteImage(sp, loadedImages);
                    float su0 = sp != null ? sp.getU0() : 0.0F, su1 = sp != null ? sp.getU1() : 1.0F;
                    float sv0 = sp != null ? sp.getV0() : 0.0F, sv1 = sp != null ? sp.getV1() : 1.0F;
                    float lu = (su1 > su0) ? (0.25F * (u0 + u1 + u2 + u3) - su0) / (su1 - su0) : 0.5F;
                    float lv = (sv1 > sv0) ? (0.25F * (v0 + v1 + v2 + v3) - sv0) / (sv1 - sv0) : 0.5F;
                    int rgb = sampleImageRgb(img, lu, lv, 0xFF888C90);

                    int b0 = tc * 9;
                    triPos[b0] = x0; triPos[b0 + 1] = y0; triPos[b0 + 2] = z0;
                    triPos[b0 + 3] = x1; triPos[b0 + 4] = y1; triPos[b0 + 5] = z1;
                    triPos[b0 + 6] = x2; triPos[b0 + 7] = y2; triPos[b0 + 8] = z2;
                    triRawRgb[tc++] = rgb;

                    int b1 = tc * 9;
                    triPos[b1] = x0; triPos[b1 + 1] = y0; triPos[b1 + 2] = z0;
                    triPos[b1 + 3] = x2; triPos[b1 + 4] = y2; triPos[b1 + 5] = z2;
                    triPos[b1 + 6] = x3; triPos[b1 + 7] = y3; triPos[b1 + 8] = z3;
                    triRawRgb[tc++] = rgb;
                }
            } finally {
                for (NativeImage img : loadedImages.values()) {
                    if (img != null) {
                        try { img.close(); } catch (Throwable ignored) {}
                    }
                }
            }
            if (tc == 0 || !Float.isFinite(minX)) return null;
            return finalizeModel(triPos, triRawRgb, tc, minX, minY, minZ, maxX, maxY, maxZ);
        } catch (Throwable ignored) {}
        //?}
        return null;
    }

    private static MachineLodModel bakeFromNMeshParts(List<NMeshPartBakedModel> parts) {
        Map<ResourceLocation, NativeImage> loadedImages = new HashMap<>();
        try {
            int totalTris = 0;
            for (NMeshPartBakedModel part : parts) {
                for (NMeshPartBakedModel.BoundSubMesh bsm : part.getSubMeshes()) {
                    totalTris += bsm.subMesh().indexCount() / 3;
                }
            }
            if (totalTris <= 0) return null;

            float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

            float[] triPos = new float[totalTris * 9];
            int[] triRawRgb = new int[totalTris];
            int triCursor = 0;
            Vector4f tmp = new Vector4f();

            for (NMeshPartBakedModel part : parts) {
                Matrix4fc mat = part.getRootTransform().getMatrix();
                boolean flipV = part.isFlipV();
                for (NMeshPartBakedModel.BoundSubMesh bsm : part.getSubMeshes()) {
                    NMeshData.SubMesh sm = bsm.subMesh();
                    NativeImage img = loadSpriteImage(bsm.sprite(), loadedImages);
                    int kdRgb = packRgb(
                            Math.round(clamp01(sm.kdR) * 255.0F),
                            Math.round(clamp01(sm.kdG) * 255.0F),
                            Math.round(clamp01(sm.kdB) * 255.0F));
                    int ic = sm.indexCount();
                    for (int i = 0; i + 2 < ic; i += 3) {
                        int i0 = sm.index(i);
                        int i1 = sm.index(i + 1);
                        int i2 = sm.index(i + 2);

                        int base = triCursor * 9;
                        tmp.set(sm.posX(i0), sm.posY(i0), sm.posZ(i0), 1.0F).mul(mat);
                        float x0 = tmp.x, y0 = tmp.y, z0 = tmp.z;
                        tmp.set(sm.posX(i1), sm.posY(i1), sm.posZ(i1), 1.0F).mul(mat);
                        float x1 = tmp.x, y1 = tmp.y, z1 = tmp.z;
                        tmp.set(sm.posX(i2), sm.posY(i2), sm.posZ(i2), 1.0F).mul(mat);
                        float x2 = tmp.x, y2 = tmp.y, z2 = tmp.z;

                        triPos[base]     = x0; triPos[base + 1] = y0; triPos[base + 2] = z0;
                        triPos[base + 3] = x1; triPos[base + 4] = y1; triPos[base + 5] = z1;
                        triPos[base + 6] = x2; triPos[base + 7] = y2; triPos[base + 8] = z2;

                        if (x0 < minX) minX = x0; if (x0 > maxX) maxX = x0;
                        if (y0 < minY) minY = y0; if (y0 > maxY) maxY = y0;
                        if (z0 < minZ) minZ = z0; if (z0 > maxZ) maxZ = z0;
                        if (x1 < minX) minX = x1; if (x1 > maxX) maxX = x1;
                        if (y1 < minY) minY = y1; if (y1 > maxY) maxY = y1;
                        if (z1 < minZ) minZ = z1; if (z1 > maxZ) maxZ = z1;
                        if (x2 < minX) minX = x2; if (x2 > maxX) maxX = x2;
                        if (y2 < minY) minY = y2; if (y2 > maxY) maxY = y2;
                        if (z2 < minZ) minZ = z2; if (z2 > maxZ) maxZ = z2;

                        // Average raw UVs without collapsing 1.0 to 0.0
                        float uc = (sm.u(i0) + sm.u(i1) + sm.u(i2)) / 3.0F;
                        float vc = (sm.v(i0) + sm.v(i1) + sm.v(i2)) / 3.0F;
                        if (flipV) vc = 1.0F - vc;
                        triRawRgb[triCursor] = sampleImageRgb(img, uc, vc, kdRgb);
                        triCursor++;
                    }
                }
            }

            if (triCursor == 0 || !Float.isFinite(minX)) return null;
            return finalizeModel(triPos, triRawRgb, triCursor, minX, minY, minZ, maxX, maxY, maxZ);
        } finally {
            for (NativeImage img : loadedImages.values()) {
                if (img != null) {
                    try { img.close(); } catch (Throwable ignored) {}
                }
            }
        }
    }

    private static MachineLodModel finalizeModel(
            float[] triPos, int[] triRawRgb, int triCount,
            float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        float dx = maxX - minX, dy = maxY - minY, dz = maxZ - minZ;
        float radius = 0.5F * (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        MachineLodModel.QuadMesh lod2Quads = voxelizeToCulledQuads(
                triPos, triRawRgb, triCount, minX, minY, minZ, maxX, maxY, maxZ, 1.0F);
        MachineLodModel.QuadMesh lod3Quads = voxelizeToCulledQuads(
                triPos, triRawRgb, triCount, minX, minY, minZ, maxX, maxY, maxZ, 2.0F);
        return new MachineLodModel(radius, lod2Quads, lod3Quads);
    }

    private static MachineLodModel.QuadMesh voxelizeToCulledQuads(
            float[] triPos, int[] triRgb, int triCount,
            float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
            float voxelSize) {
        int gx0 = (int) Math.floor(minX / voxelSize);
        int gy0 = (int) Math.floor(minY / voxelSize);
        int gz0 = (int) Math.floor(minZ / voxelSize);
        int sx = Math.min(MAX_VOXEL_DIM, Math.max(1, (int) Math.floor(maxX / voxelSize) - gx0 + 1));
        int sy = Math.min(MAX_VOXEL_DIM, Math.max(1, (int) Math.floor(maxY / voxelSize) - gy0 + 1));
        int sz = Math.min(MAX_VOXEL_DIM, Math.max(1, (int) Math.floor(maxZ / voxelSize) - gz0 + 1));

        int totalCells = sx * sy * sz;
        int[] sumR = new int[totalCells];
        int[] sumG = new int[totalCells];
        int[] sumB = new int[totalCells];
        int[] count = new int[totalCells];

        float invS = 1.0F / voxelSize;
        float step = voxelSize * 0.45F;
        for (int t = 0; t < triCount; t++) {
            int b = t * 9;
            float x0 = triPos[b], y0 = triPos[b + 1], z0 = triPos[b + 2];
            float x1 = triPos[b + 3], y1 = triPos[b + 4], z1 = triPos[b + 5];
            float x2 = triPos[b + 6], y2 = triPos[b + 7], z2 = triPos[b + 8];
            int rgb = triRgb[t];
            int cr = (rgb >>> 16) & 0xFF;
            int cg = (rgb >>> 8) & 0xFF;
            int cb = rgb & 0xFF;

            float e1 = dist3(x0, y0, z0, x1, y1, z1);
            float e2 = dist3(x0, y0, z0, x2, y2, z2);
            float e3 = dist3(x1, y1, z1, x2, y2, z2);
            int n = Math.min(16, Math.max(1, (int) Math.ceil(Math.max(e1, Math.max(e2, e3)) / step)));

            if (n == 1) {
                accumulateVoxel(sumR, sumG, sumB, count, sx, sy, sz, gx0, gy0, gz0, invS,
                        (x0 + x1 + x2) / 3.0F, (y0 + y1 + y2) / 3.0F, (z0 + z1 + z2) / 3.0F, cr, cg, cb);
            } else {
                float invN = 1.0F / n;
                for (int r = 0; r <= n; r++) {
                    float a = r * invN;
                    int rem = n - r;
                    for (int c = 0; c <= rem; c++) {
                        float beta = c * invN;
                        float gamma = 1.0F - a - beta;
                        float px = gamma * x0 + a * x1 + beta * x2;
                        float py = gamma * y0 + a * y1 + beta * y2;
                        float pz = gamma * z0 + a * z1 + beta * z2;
                        accumulateVoxel(sumR, sumG, sumB, count, sx, sy, sz, gx0, gy0, gz0, invS, px, py, pz, cr, cg, cb);
                    }
                }
            }
        }

        int occupied = 0;
        for (int i = 0; i < totalCells; i++) {
            if (count[i] > 0) occupied++;
        }
        if (occupied == 0) {
            return new MachineLodModel.QuadMesh(new float[0], new int[0]);
        }

        int[] occIdx = new int[occupied];
        float[] occR = new float[occupied];
        float[] occG = new float[occupied];
        float[] occB = new float[occupied];
        int oi = 0;
        for (int i = 0; i < totalCells; i++) {
            int c = count[i];
            if (c > 0) {
                occIdx[oi] = i;
                occR[oi] = sumR[i] / (float) c;
                occG[oi] = sumG[i] / (float) c;
                occB[oi] = sumB[i] / (float) c;
                oi++;
            }
        }

        int k = Math.min(PALETTE_SIZE, occupied);
        float[] palR = new float[k];
        float[] palG = new float[k];
        float[] palB = new float[k];
        for (int p = 0; p < k; p++) {
            int pick = (p * occupied) / k;
            palR[p] = occR[pick];
            palG[p] = occG[pick];
            palB[p] = occB[pick];
        }

        byte[] grid = new byte[totalCells];
        float[] accR = new float[k];
        float[] accG = new float[k];
        float[] accB = new float[k];
        int[] accC = new int[k];
        for (int iter = 0; iter < 4; iter++) {
            java.util.Arrays.fill(accR, 0);
            java.util.Arrays.fill(accG, 0);
            java.util.Arrays.fill(accB, 0);
            java.util.Arrays.fill(accC, 0);
            for (int j = 0; j < occupied; j++) {
                int best = 0;
                float bestD = Float.POSITIVE_INFINITY;
                for (int p = 0; p < k; p++) {
                    float dr = occR[j] - palR[p];
                    float dg = occG[j] - palG[p];
                    float db = occB[j] - palB[p];
                    float d = dr * dr + dg * dg + db * db;
                    if (d < bestD) { bestD = d; best = p; }
                }
                grid[occIdx[j]] = (byte) (best + 1);
                accR[best] += occR[j];
                accG[best] += occG[j];
                accB[best] += occB[j];
                accC[best]++;
            }
            for (int p = 0; p < k; p++) {
                if (accC[p] > 0) {
                    palR[p] = accR[p] / accC[p];
                    palG[p] = accG[p] / accC[p];
                    palB[p] = accB[p] / accC[p];
                }
            }
        }

        int[] palRgb = new int[k + 1];
        for (int p = 0; p < k; p++) {
            palRgb[p + 1] = packRgb(Math.round(palR[p]), Math.round(palG[p]), Math.round(palB[p]));
        }

        List<Float> posList = new ArrayList<>();
        List<Integer> colList = new ArrayList<>();
        int[] dims = { sx, sy, sz };
        int[] g0 = { gx0, gy0, gz0 };
        float spanY = Math.max(sy * voxelSize, 0.1F);

        for (int axis = 0; axis < 3; axis++) {
            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            int duMax = dims[u];
            int dvMax = dims[v];
            byte[] mask = new byte[duMax * dvMax];

            for (int sign = -1; sign <= 1; sign += 2) {
                float nx = axis == 0 ? sign : 0;
                float ny = axis == 1 ? sign : 0;
                float nz = axis == 2 ? sign : 0;
                float faceShade = directionalShade(nx, ny, nz);

                for (int slice = 0; slice < dims[axis]; slice++) {
                    java.util.Arrays.fill(mask, (byte) 0);
                    int nSlice = slice + sign;
                    for (int iv = 0; iv < dvMax; iv++) {
                        for (int iu = 0; iu < duMax; iu++) {
                            int x = axis == 0 ? slice : (u == 0 ? iu : iv);
                            int y = axis == 1 ? slice : (u == 1 ? iu : iv);
                            int z = axis == 2 ? slice : (u == 2 ? iu : iv);
                            byte cur = grid[(y * sz + z) * sx + x];
                            if (cur == 0) continue;
                            boolean neighborSolid = false;
                            if (nSlice >= 0 && nSlice < dims[axis]) {
                                int nxI = axis == 0 ? nSlice : x;
                                int nyI = axis == 1 ? nSlice : y;
                                int nzI = axis == 2 ? nSlice : z;
                                neighborSolid = grid[(nyI * sz + nzI) * sx + nxI] != 0;
                            }
                            if (!neighborSolid) {
                                mask[iv * duMax + iu] = cur;
                            }
                        }
                    }

                    for (int iv = 0; iv < dvMax; iv++) {
                        for (int iu = 0; iu < duMax; iu++) {
                            byte val = mask[iv * duMax + iu];
                            if (val == 0) continue;
                            int w = 1;
                            while (iu + w < duMax && mask[iv * duMax + iu + w] == val) w++;
                            int h = 1;
                            outer:
                            while (iv + h < dvMax) {
                                for (int kU = 0; kU < w; kU++) {
                                    if (mask[(iv + h) * duMax + iu + kU] != val) break outer;
                                }
                                h++;
                            }
                            for (int kV = 0; kV < h; kV++) {
                                for (int kU = 0; kU < w; kU++) {
                                    mask[(iv + kV) * duMax + iu + kU] = 0;
                                }
                            }

                            float planeCoord = (g0[axis] + slice + (sign > 0 ? 1 : 0)) * voxelSize;
                            float u0 = (g0[u] + iu) * voxelSize;
                            float u1 = (g0[u] + iu + w) * voxelSize;
                            float v0 = (g0[v] + iv) * voxelSize;
                            float v1 = (g0[v] + iv + h) * voxelSize;

                            float[] q0 = new float[3], q1 = new float[3], q2 = new float[3], q3 = new float[3];
                            q0[axis] = q1[axis] = q2[axis] = q3[axis] = planeCoord;
                            if (sign > 0) {
                                q0[u] = u0; q0[v] = v0;
                                q1[u] = u1; q1[v] = v0;
                                q2[u] = u1; q2[v] = v1;
                                q3[u] = u0; q3[v] = v1;
                            } else {
                                q0[u] = u0; q0[v] = v0;
                                q1[u] = u0; q1[v] = v1;
                                q2[u] = u1; q2[v] = v1;
                                q3[u] = u1; q3[v] = v0;
                            }
                            posList.add(q0[0]); posList.add(q0[1]); posList.add(q0[2]);
                            posList.add(q1[0]); posList.add(q1[1]); posList.add(q1[2]);
                            posList.add(q2[0]); posList.add(q2[1]); posList.add(q2[2]);
                            posList.add(q3[0]); posList.add(q3[1]); posList.add(q3[2]);

                            float yCenter = 0.25F * (q0[1] + q1[1] + q2[1] + q3[1]);
                            float ao = 0.86F + 0.14F * clamp01((yCenter - g0[1] * voxelSize) / spanY);
                            colList.add(applyShade(palRgb[val & 0xFF], faceShade * ao));
                        }
                    }
                }
            }
        }

        float[] posArr = new float[posList.size()];
        for (int i = 0; i < posArr.length; i++) posArr[i] = posList.get(i);
        int[] colArr = new int[colList.size()];
        for (int i = 0; i < colArr.length; i++) colArr[i] = colList.get(i);
        return new MachineLodModel.QuadMesh(posArr, colArr);
    }

    private static void accumulateVoxel(int[] sumR, int[] sumG, int[] sumB, int[] count,
                                        int sx, int sy, int sz, int gx0, int gy0, int gz0,
                                        float invS, float px, float py, float pz, int r, int g, int b) {
        int ix = (int) Math.floor(px * invS) - gx0;
        int iy = (int) Math.floor(py * invS) - gy0;
        int iz = (int) Math.floor(pz * invS) - gz0;
        if (ix < 0 || ix >= sx || iy < 0 || iy >= sy || iz < 0 || iz >= sz) return;
        int idx = (iy * sz + iz) * sx + ix;
        sumR[idx] += r;
        sumG[idx] += g;
        sumB[idx] += b;
        count[idx]++;
    }

    private static MachineLodModel bakeSingleBoxFallback(AABB bb, int rgb) {
        float x0 = (float) bb.minX, y0 = (float) bb.minY, z0 = (float) bb.minZ;
        float x1 = (float) bb.maxX, y1 = (float) bb.maxY, z1 = (float) bb.maxZ;
        float[] pos = {
                x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0,
                x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1,
                x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1,
                x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0
        };
        int[] cols = {
                applyShade(rgb, 1.0F), applyShade(rgb, 0.55F),
                applyShade(rgb, 0.82F), applyShade(rgb, 0.82F),
                applyShade(rgb, 0.68F), applyShade(rgb, 0.68F)
        };
        MachineLodModel.QuadMesh mesh = new MachineLodModel.QuadMesh(pos, cols);
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float radius = 0.5F * (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        return new MachineLodModel(radius, mesh, mesh);
    }

    @Nullable
    private static NativeImage loadSpriteImage(@Nullable TextureAtlasSprite sprite,
                                               Map<ResourceLocation, NativeImage> cache) {
        if (sprite == null || sprite.contents() == null) return null;
        ResourceLocation name = sprite.contents().name();
        if (cache.containsKey(name)) return cache.get(name);
        NativeImage loaded = null;
        try {
            //? if < 1.21.1 {
            ResourceLocation texPath = new ResourceLocation(
                    name.getNamespace(), "textures/" + name.getPath() + ".png");
            //?} else {
            /*ResourceLocation texPath = ResourceLocation.fromNamespaceAndPath(
                    name.getNamespace(), "textures/" + name.getPath() + ".png");
            *///?}
            Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(texPath);
            if (res.isPresent()) {
                try (InputStream in = res.get().open()) {
                    loaded = NativeImage.read(in);
                }
            }
        } catch (Throwable ignored) {}
        cache.put(name, loaded);
        return loaded;
    }

    private static int sampleImageRgb(@Nullable NativeImage img, float u, float v, int fallbackRgb) {
        if (img == null) return fallbackRgb;
        int w = img.getWidth();
        int h = img.getHeight();
        if (w <= 0 || h <= 0) return fallbackRgb;
        float uu = safeUv01(u);
        float vv = safeUv01(v);
        int x = Math.max(0, Math.min(w - 1, (int) (uu * (w - 1))));
        int y = Math.max(0, Math.min(h - 1, (int) (vv * (h - 1))));
        //? if <26.1 {
        int abgr = img.getPixelRGBA(x, y);
        int a = (abgr >>> 24) & 0xFF;
        if (a < 64) return fallbackRgb;
        int r = abgr & 0xFF;
        int g = (abgr >>> 8) & 0xFF;
        int b = (abgr >>> 16) & 0xFF;
        return packRgb(r, g, b);
        //?} else {
        /*int argb = img.getPixel(x, y);
        int a = (argb >>> 24) & 0xFF;
        if (a < 64) return fallbackRgb;
        return 0xFF000000 | (argb & 0x00FFFFFF);
        *///?}
    }

    /** Preserves [0, 1] inclusively (never collapsing 1.0 to 0.0); wraps only out-of-range tiled UVs. */
    private static float safeUv01(float v) {
        if (v >= 0.0F && v <= 1.0F) return v;
        float w = v - (float) Math.floor(v);
        return w < 0.0F ? w + 1.0F : w;
    }

    private static float directionalShade(float nx, float ny, float nz) {
        float sun = Math.abs(nx * 0.50F + ny * 0.74F + nz * 0.45F);
        float hemi = 0.5F + 0.5F * ny;
        return clamp01(0.48F + 0.40F * sun + 0.12F * hemi);
    }

    private static int applyShade(int rgb, float shade) {
        int r = Math.min(255, Math.max(0, Math.round(((rgb >>> 16) & 0xFF) * shade)));
        int g = Math.min(255, Math.max(0, Math.round(((rgb >>> 8) & 0xFF) * shade)));
        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * shade)));
        return packRgb(r, g, b);
    }

    private static int packRgb(int r, int g, int b) {
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    private static float dist3(float x0, float y0, float z0, float x1, float y1, float z1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}

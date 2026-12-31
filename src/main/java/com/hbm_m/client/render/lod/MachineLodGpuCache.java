package com.hbm_m.client.render.lod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.world.lod.MachineLodPacking;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
//? if <26.1 {
import com.mojang.blaze3d.vertex.VertexBuffer;
//?}
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Static GPU {@link VertexBuffer} cache for far-horizon voxelized regions ({@code LOD2} 1.0m
 * and {@code LOD3} 2.0m when DH/Voxy terrain compresses into {@code 2x2} / {@code 4x4+} cubes).
 *
 * <p>One cached VBO per {@code (dimension, 256x256 regionKey, tier)}, rebuilt ONLY when
 * {@code region.version} changes -> 1 draw call per distant region.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class MachineLodGpuCache {

    //? if <26.1 {
    private record RegionCacheKey(ResourceLocation dim, long regionKey, int tier) {}

    private static final class RegionVbo {
        final int version;
        final VertexBuffer vbo;

        RegionVbo(int version, @Nullable VertexBuffer vbo) {
            this.version = version;
            this.vbo = vbo;
        }

        void close() {
            if (vbo != null) {
                try { vbo.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static final Map<RegionCacheKey, RegionVbo> REGION_VBOS = new HashMap<>();
    //?}

    private MachineLodGpuCache() {}

    public static void clear() {
        //? if <26.1 {
        for (RegionVbo rv : REGION_VBOS.values()) {
            rv.close();
        }
        REGION_VBOS.clear();
        //?}
    }

    //? if <26.1 {
    @Nullable
    public static VertexBuffer getOrBuildRegionVbo(ResourceLocation dim, MachineLodClientRegistry.RegionView region, int tier) {
        RegionCacheKey key = new RegionCacheKey(dim, region.regionKey(), tier);
        RegionVbo cached = REGION_VBOS.get(key);
        if (cached != null && cached.version == region.version()) {
            return cached.vbo;
        }
        if (cached != null) {
            cached.close();
        }

        int originX = MachineLodPacking.regionX(region.regionKey()) << MachineLodPacking.REGION_SHIFT;
        int originZ = MachineLodPacking.regionZ(region.regionKey()) << MachineLodPacking.REGION_SHIFT;

        List<MachineLodClientRegistry.ClientEntry> entries = region.entries();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = null;
        int quadCount = 0;

        for (int i = 0, n = entries.size(); i < n; i++) {
            MachineLodClientRegistry.ClientEntry e = entries.get(i);
            MachineLodModel model = MachineLodAssetBake.getOrBake(e.state());
            if (model == null || model.isEmpty()) continue;
            MachineLodModel.QuadMesh qm = (tier <= 1)
                    ? model.lod2Quads
                    : (model.lod3Quads != null ? model.lod3Quads : model.lod2Quads);
            if (qm == null || qm.quadCount() == 0) continue;

            if (buf == null) {
                //? if < 1.21.1 {
                buf = tess.getBuilder();
                buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                //?} else {
                /*buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                *///?}
            }

            float ox = e.x() - originX;
            float oy = e.y();
            float oz = e.z() - originZ;
            float lightMul = 0.38F + 0.62F * (e.skyLight() / 15.0F);
            int rot = facingSteps(e.facing());
            float[] pos = qm.positions();
            int[] cols = qm.rgbColors();
            for (int q = 0, qn = cols.length; q < qn; q++) {
                int argb = cols[q];
                float r = (((argb >>> 16) & 0xFF) / 255.0F) * lightMul;
                float g = (((argb >>> 8) & 0xFF) / 255.0F) * lightMul;
                float b = ((argb & 0xFF) / 255.0F) * lightMul;
                int base = q * 12;
                emitRotatedRegionVert(buf, pos[base],     pos[base + 1],  pos[base + 2],  ox, oy, oz, rot, r, g, b);
                emitRotatedRegionVert(buf, pos[base + 3], pos[base + 4],  pos[base + 5],  ox, oy, oz, rot, r, g, b);
                emitRotatedRegionVert(buf, pos[base + 6], pos[base + 7],  pos[base + 8],  ox, oy, oz, rot, r, g, b);
                emitRotatedRegionVert(buf, pos[base + 9], pos[base + 10], pos[base + 11], ox, oy, oz, rot, r, g, b);
                quadCount++;
            }
        }

        if (quadCount == 0 || buf == null) {
            REGION_VBOS.put(key, new RegionVbo(region.version(), null));
            return null;
        }

        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        //? if < 1.21.1 {
        vbo.bind();
        vbo.upload(buf.end());
        VertexBuffer.unbind();
        //?} else {
        /*var built = buf.build();
        if (built == null) {
            vbo.close();
            REGION_VBOS.put(key, new RegionVbo(region.version(), null));
            return null;
        }
        vbo.bind();
        vbo.upload(built);
        VertexBuffer.unbind();
        *///?}

        REGION_VBOS.put(key, new RegionVbo(region.version(), vbo));
        return vbo;
    }

    private static void emitRotatedRegionVert(BufferBuilder buf,
                                              float lx, float ly, float lz,
                                              float ox, float oy, float oz, int rot,
                                              float r, float g, float b) {
        float cx = lx - 0.5F;
        float cz = lz - 0.5F;
        float rx, rz;
        switch (rot) {
            case 1 -> { rx = -cz; rz =  cx; }
            case 2 -> { rx = -cx; rz = -cz; }
            case 3 -> { rx =  cz; rz = -cx; }
            default -> { rx = cx; rz =  cz; }
        }
        float vx = ox + rx + 0.5F;
        float vy = oy + ly;
        float vz = oz + rz + 0.5F;
        //? if < 1.21.1 {
        buf.vertex(vx, vy, vz).color(r, g, b, 1.0F).endVertex();
        //?} else {
        /*buf.addVertex(vx, vy, vz).setColor(r, g, b, 1.0F);
        *///?}
    }

    private static int facingSteps(Direction facing) {
        if (facing == null) return 0;
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }
    //?}
}

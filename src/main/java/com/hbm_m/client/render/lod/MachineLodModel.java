package com.hbm_m.client.render.lod;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Immutable far-horizon voxelized LOD meshes ({@code LOD2} 1.0m and {@code LOD3} 2.0m)
 * plus bounding radius for a single {@code BlockState}.
 *
 * <p>{@code LOD1} ({@code detailLevel == 0}) is rendered directly by Nucleus
 * ({@link NucleusFarLodPass} -> {@code MachineBer.collectFarLod} -> {@code InstancedStaticPartRenderer}),
 * so this class only holds coarse greedy-merged quads for DH/Voxy {@code 2x2} and {@code 4x4+} terrain.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class MachineLodModel {

    /**
     * Flat untextured quad buffer for far voxelized LODs:
     * {@code positions} has 12 floats per quad (4 vertices * 3 floats),
     * {@code rgbColors} has 1 packed 0xFF_RR_GG_BB int per quad with baked directional + AO shading.
     */
    public record QuadMesh(float[] positions, int[] rgbColors) {
        public int quadCount() {
            return rgbColors.length;
        }
    }

    public final float boundingRadius;
    public final QuadMesh lod2Quads; // 1.0m greedy face-culled mesh (detailLevel == 1)
    public final QuadMesh lod3Quads; // 2.0m coarse greedy face-culled mesh (detailLevel >= 2)

    public MachineLodModel(float boundingRadius, QuadMesh lod2Quads, QuadMesh lod3Quads) {
        this.boundingRadius = Math.max(0.5F, boundingRadius);
        this.lod2Quads = lod2Quads;
        this.lod3Quads = lod3Quads;
    }

    public boolean isEmpty() {
        return (lod2Quads == null || lod2Quads.quadCount() == 0)
                && (lod3Quads == null || lod3Quads.quadCount() == 0);
    }
}

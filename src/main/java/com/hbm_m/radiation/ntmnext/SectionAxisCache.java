// Port-specific class (NTM Modernized), Stage 3 of the NTM-Next radiation system.

package com.hbm_m.radiation.ntmnext;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * Axis diffusivity of uniform sections ("column model", Stage 3).
 *
 * <p>Stage 2 averaged the block conductances of a section harmonically (everything in series). As
 * a result, a single dense wall barely had any effect, and a section half-filled with dirt impeded
 * lateral spread above the ground too strongly. Now it is computed per axis: each of the 256 block
 * columns along the axis is a series connection (resistances add up), and the columns are in
 * parallel (conductances average arithmetically). Result per axis: {@code D = mean(16 / sum r)}.
 * A closed wall across the axis blocks all columns; a ground layer parallel to the axis leaves
 * the air columns open.
 *
 * <p>Cost: one pass over 4096 blocks for all three radiation types together, only for sections with
 * mixed material (uniform sections via histogram). Cached per dimension and section; invalidated on
 * block change (Mixin) and chunk unload.
 */
final class SectionAxisCache {

    private static final Map<ServerLevel, ConcurrentHashMap<Long, float[]>> CACHE =
            new ConcurrentHashMap<>();

    private static final ThreadLocal<double[]> TL_ACC =
            ThreadLocal.withInitial(() -> new double[RadiationType.FIELD_COUNT * 3 * 256]);

    private SectionAxisCache() {}

    /** Writes the 3 axis values (X, Y, Z) of {@code data}'s type to dst[off..off+2]. */
    static void fill(
            WorldRadiationData data,
            long sectionKey,
            @Nullable LevelChunkSection section,
            float[] dst,
            int off) {
        float[] all;
        if (section == null || section.hasOnlyAir()) {
            all = null;
        } else {
            all =
                    CACHE.computeIfAbsent(data.world, w -> new ConcurrentHashMap<>())
                            .computeIfAbsent(sectionKey, k -> compute(section));
        }
        int base = data.type.ordinal() * 3;
        for (int a = 0; a < 3; a++) {
            dst[off + a] = all == null ? RadiationDiffusivity.NEUTRAL : all[base + a];
        }
    }

    static void invalidate(ServerLevel level, long sectionKey) {
        ConcurrentHashMap<Long, float[]> map = CACHE.get(level);
        if (map != null) map.remove(sectionKey);
    }

    static void invalidateChunk(ServerLevel level, int cx, int cz) {
        ConcurrentHashMap<Long, float[]> map = CACHE.get(level);
        if (map == null) return;
        int min = level.getMinSection();
        int max = level.getMaxSection();
        for (int sy = min; sy < max; sy++) {
            map.remove(net.minecraft.core.SectionPos.asLong(cx, sy, cz));
        }
    }

    static void clear(@Nullable ServerLevel level) {
        if (level == null) CACHE.clear();
        else CACHE.remove(level);
    }

    /** float[9]: X, Y, Z axes per type (gamma, neutron, beta). */
    private static float[] compute(LevelChunkSection section) {
        float[] out = new float[RadiationType.FIELD_COUNT * 3];
        Arrays.fill(out, RadiationDiffusivity.NEUTRAL);
        float[][] res = RadiationShieldingTable.res;
        if (res[0].length == 0) return out;
        PalettedContainer<BlockState> container = section.getStates();

        // Uniform material: identical columns -> D = 1/r on all axes.
        BlockState[] single = {null};
        int[] distinct = {0};
        container.count(
                (state, n) -> {
                    distinct[0]++;
                    single[0] = state;
                });
        if (distinct[0] == 1 && single[0] != null) {
            int id = Block.BLOCK_STATE_REGISTRY.getId(single[0]);
            for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
                float r = id >= 0 && id < res[t].length ? res[t][id] : 1.0F;
                float d = RadiationDiffusivity.clamp(1.0F / r);
                out[t * 3] = d;
                out[t * 3 + 1] = d;
                out[t * 3 + 2] = d;
            }
            return out;
        }

        double[] acc = TL_ACC.get();
        Arrays.fill(acc, 0.0D);
        for (int i = 0; i < SectionScanner.SECTION_BLOCK_COUNT; i++) {
            int x = i & 15, z = (i >>> 4) & 15, y = i >>> 8;
            BlockState state = container.get(x, y, z);
            int id = Block.BLOCK_STATE_REGISTRY.getId(state);
            for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
                double r = id >= 0 && id < res[t].length ? res[t][id] : 1.0D;
                int b = t * 3 * 256;
                acc[b + (y << 4 | z)] += r; // X-Spalte
                acc[b + 256 + (x << 4 | z)] += r; // Y-Spalte
                acc[b + 512 + (x << 4 | y)] += r; // Z-Spalte
            }
        }
        for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
            for (int a = 0; a < 3; a++) {
                int b = (t * 3 + a) * 256;
                double sum = 0.0D;
                for (int line = 0; line < 256; line++) sum += 16.0D / acc[b + line];
                out[t * 3 + a] = RadiationDiffusivity.clamp((float) (sum / 256.0D));
            }
        }
        return out;
    }
}

// Port-specific class (NTM Modernized), Stage 2 of the NTM-Next radiation system.

package com.hbm_m.radiation.ntmnext;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Radiation type mix per source block (gamma, neutron, beta, alpha fractions; sum is normalized).
 *
 * <p>Existing sources in the port call {@code incrementRad(level, x, y, z, rad)} at their own
 * block position (BlockHazard, RBMK rods, reactors ...). The mix is therefore derived from the
 * block at the emission position ({@code data/<ns>/ntm_radiation/source_mix/}), without requiring
 * callers to be changed. Unknown blocks and emissions into air (explosions, fallout rain) use
 * {@link NtmRadiationConfig#defaultMix}.
 */
public final class SourceMixTable {

    private static final Reference2ObjectOpenHashMap<Block, float[]> BY_BLOCK =
            new Reference2ObjectOpenHashMap<>();
    private static final Reference2IntOpenHashMap<Block> PRIORITY = new Reference2IntOpenHashMap<>();
    /** Stage 3: split across contamination groups per block (otherwise fallout split). */
    private static final Reference2ObjectOpenHashMap<Block, float[]> CONTAMINATION =
            new Reference2ObjectOpenHashMap<>();

    private SourceMixTable() {}

    static void clear() {
        BY_BLOCK.clear();
        PRIORITY.clear();
        CONTAMINATION.clear();
    }

    static void put(Block block, float[] mix, int priority) {
        if (PRIORITY.containsKey(block) && PRIORITY.getInt(block) > priority) return;
        BY_BLOCK.put(block, normalize(mix));
        PRIORITY.put(block, priority);
    }

    /** Normalized to sum 1 (if sum is 0: default mix). */
    static float[] normalize(float[] mix) {
        float sum = 0.0F;
        for (float v : mix) sum += Math.max(0.0F, v);
        if (!(sum > 0.0F)) return NtmRadiationConfig.defaultMix.clone();
        float[] out = new float[RadiationType.MIX_COUNT];
        for (int i = 0; i < out.length && i < mix.length; i++) out[i] = Math.max(0.0F, mix[i]) / sum;
        return out;
    }

    /** Mix for the block at the emission position. Do not modify. */
    public static float[] mixFor(BlockState state) {
        float[] mix = BY_BLOCK.get(state.getBlock());
        return mix != null ? mix : NtmRadiationConfig.defaultMix;
    }

    /** Mix of a single type (for the typed API). */
    public static float[] single(RadiationType type) {
        float[] mix = new float[RadiationType.MIX_COUNT];
        mix[type.ordinal()] = 1.0F;
        return mix;
    }

    static void putContamination(Block block, float[] split) {
        float sum = 0.0F;
        for (float v : split) sum += Math.max(0.0F, v);
        if (!(sum > 0.0F)) return;
        float[] out = new float[ContaminationGroup.COUNT];
        for (int i = 0; i < out.length && i < split.length; i++) out[i] = Math.max(0.0F, split[i]) / sum;
        CONTAMINATION.put(block, out);
    }

    /** Does the block have its own mix entry (= known source block)? */
    static boolean hasEntry(BlockState state) {
        return BY_BLOCK.containsKey(state.getBlock());
    }

    /** Contamination group split for emission at this block. Do not modify. */
    static float[] contaminationSplitFor(BlockState state) {
        float[] split = CONTAMINATION.get(state.getBlock());
        return split != null ? split : NtmRadiationConfig.falloutSplit;
    }

    static int size() {
        return BY_BLOCK.size();
    }
}

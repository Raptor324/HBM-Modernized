// Port-specific class (NTM Modernized), Stage 2 of the NTM Next radiation system.

package com.hbm_m.radiation.ntmnext;

import com.hbm_m.main.MainRegistry;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Material shielding per BlockState and radiation type by half-value layer (HVL, in blocks).
 *
 * <p>Beer-Lambert: transmission through a distance L in material = 2^(-L / HVL) = exp(-mu * L) with
 * mu = ln2 / HVL. The values have realistic orders of magnitude (lead << concrete << dirt for gamma,
 * hydrogen-rich materials strong against neutrons, beta stopped by almost anything solid), but
 * compressed to HBM game scale (1 block of concrete is ~1 HVL here instead of ~20).
 *
 * <p>Usage:
 * <ul>
 *   <li>Field (solver): block diffusivity D = exp(-mu) as conductance per cell; the section/pocket
 *       averages harmonically (series connection) as in the original diffusivity model.</li>
 *   <li>Near field: exact Beer-Lambert factor along the ray source -> query point.</li>
 * </ul>
 *
 * <p>Value sources: JSON {@code data/<ns>/ntm_radiation/shielding/*.json}, otherwise fallback from
 * block properties (air, fluid, collision shape, sound, explosion resistance), so that blocks from
 * other mods also receive sensible values. Precomputed as arrays per BlockState ID.
 */
public final class RadiationShieldingTable {

    static final float INF = Float.POSITIVE_INFINITY;
    /** Upper bound for mu per block (2^-29 transmission), keeps exp() stable. */
    static final float MU_MAX = 20.0F;
    /** Lower bound of block diffusivity. */
    static final float D_MIN = 1.0e-4F;

    /** Explicit HVL per block (gamma, neutron, beta); NaN = use fallback. */
    static final Reference2ObjectOpenHashMap<Block, float[]> EXPLICIT = new Reference2ObjectOpenHashMap<>();
    private static final Reference2ObjectOpenHashMap<Block, Integer> EXPLICIT_PRIORITY =
            new Reference2ObjectOpenHashMap<>();

    /** mu[type][stateId] and D[type][stateId]. */
    private static float[][] mu = new float[RadiationType.FIELD_COUNT][0];
    private static float[][] diff = new float[RadiationType.FIELD_COUNT][0];
    /**
     * Stage 3: diffusion resistance per block r = 1 + L * (e^mu - 1), L = wall_length_scale (16).
     * This way a single wall layer attenuates flux through a 16-block column by exactly the
     * Beer-Lambert factor e^-mu (column: 15 + r = 16 * e^mu), instead of only by r/16 as with r = e^mu.
     */
    static float[][] res = new float[RadiationType.FIELD_COUNT][0];
    private static boolean loaded;

    private RadiationShieldingTable() {}

    static void clear() {
        EXPLICIT.clear();
        EXPLICIT_PRIORITY.clear();
        for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
            mu[t] = new float[0];
            diff[t] = new float[0];
            res[t] = new float[0];
        }
        loaded = false;
    }

    /** Entry from JSON; higher priority wins, on tie the later one wins. */
    static void put(Block block, float[] hvl, int priority) {
        Integer old = EXPLICIT_PRIORITY.get(block);
        if (old != null && old > priority) return;
        float[] merged = EXPLICIT.get(block);
        if (merged == null || old == null || old < priority) {
            merged = new float[] {Float.NaN, Float.NaN, Float.NaN};
        }
        for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
            if (!Float.isNaN(hvl[t])) merged[t] = hvl[t];
        }
        EXPLICIT.put(block, merged);
        EXPLICIT_PRIORITY.put(block, priority);
    }

    /** Precompute all BlockStates (server start, after loading the JSON files). */
    static void bake() {
        int size = Block.BLOCK_STATE_REGISTRY.size();
        for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
            mu[t] = new float[size];
            diff[t] = new float[size];
            res[t] = new float[size];
            Arrays.fill(diff[t], 1.0F);
            Arrays.fill(res[t], 1.0F);
        }
        int nonNeutral = 0;
        float[] hvl = new float[RadiationType.FIELD_COUNT];
        for (int id = 0; id < size; id++) {
            BlockState state = Block.BLOCK_STATE_REGISTRY.byId(id);
            if (state == null) continue;
            float fill = fallback(state, hvl);
            float[] explicit = EXPLICIT.get(state.getBlock());
            if (explicit != null) {
                for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
                    if (!Float.isNaN(explicit[t])) hvl[t] = explicit[t];
                }
            }
            boolean any = false;
            for (int t = 0; t < RadiationType.FIELD_COUNT; t++) {
                float h = (float) (hvl[t] * NtmRadiationConfig.hvlScale[t]);
                float m = (h > 0.0F && Float.isFinite(h)) ? (float) (Math.log(2.0D) / h) * fill : 0.0F;
                if (m > MU_MAX) m = MU_MAX;
                mu[t][id] = m;
                float r = (float) (1.0D + NtmRadiationConfig.wallScale * (Math.exp(m) - 1.0D));
                if (!Float.isFinite(r) || r > 1.0e9F) r = 1.0e9F;
                res[t][id] = r;
                diff[t][id] = Math.max(D_MIN, 1.0F / r);
                any |= m > 0.0F;
            }
            if (any) nonNeutral++;
        }
        loaded = true;
        MainRegistry.LOGGER.info(
                "[NtmRadiation] shielding table: {} explicit blocks, {} of {} states attenuate",
                EXPLICIT.size(),
                nonNeutral,
                size);
    }

    /**
     * Fallback HVL from block properties into {@code out} (gamma, neutron, beta).
     *
     * @return fill factor 0..1 (partial blocks like stairs/slabs shield only half).
     */
    static float fallback(BlockState state, float[] out) {
        if (state.isAir()) {
            out[0] = INF;
            out[1] = INF;
            out[2] = INF;
            return 0.0F;
        }
        FluidState fluid = state.getFluidState();
        if (state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
            if (fluid.is(FluidTags.LAVA)) {
                set(out, 2.0F, 3.0F, 0.2F);
            } else {
                // Water and water-like fluids: hydrogen-rich -> neutron moderator.
                set(out, 4.0F, 0.5F, 0.5F);
            }
            return 1.0F;
        }
        if (state.is(BlockTags.LEAVES)) {
            set(out, 8.0F, 4.0F, 1.0F);
            return 1.0F;
        }
        boolean emptyShape;
        boolean fullShape;
        try {
            emptyShape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
            fullShape = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException ex) {
            emptyShape = false;
            fullShape = true;
        }
        if (emptyShape) {
            // Plants, torches, carpet ...: only beta is slightly attenuated.
            set(out, INF, INF, 2.0F);
            return 1.0F;
        }
        float fill = fullShape ? 1.0F : 0.5F;
        SoundType sound = state.getSoundType();
        float resistance = state.getBlock().getExplosionResistance();
        if (sound == SoundType.GLASS || !state.canOcclude() && fullShape) {
            set(out, 8.0F, 6.0F, 0.2F);
        } else if (sound == SoundType.WOOD
                || sound == SoundType.BAMBOO_WOOD
                || sound == SoundType.NETHER_WOOD
                || sound == SoundType.CHERRY_WOOD
                || sound == SoundType.WOOL) {
            // Organic, hydrogen-containing: weak against gamma, decent against neutrons.
            set(out, 5.0F, 1.5F, 0.1F);
        } else if (sound == SoundType.METAL
                || sound == SoundType.NETHERITE_BLOCK
                || sound == SoundType.ANVIL
                || sound == SoundType.CHAIN) {
            if (resistance >= 100.0F) set(out, 0.4F, 3.0F, 0.05F);
            else set(out, 0.6F, 3.0F, 0.05F);
        } else if (resistance < 1.0F) {
            // Erde, Sand, Kies, Schnee ...
            set(out, 2.5F, 2.0F, 0.1F);
        } else if (resistance < 10.0F) {
            // Stone, vanilla bricks, ore ...
            set(out, 1.5F, 2.0F, 0.1F);
        } else if (resistance < 100.0F) {
            set(out, 1.0F, 1.2F, 0.08F);
        } else {
            set(out, 0.7F, 1.0F, 0.05F);
        }
        return fill;
    }

    private static void set(float[] out, float gamma, float neutron, float beta) {
        out[0] = gamma;
        out[1] = neutron;
        out[2] = beta;
    }

    static boolean isLoaded() {
        return loaded;
    }

    /** Attenuation mu (per block path length) for the type. */
    static float mu(RadiationType type, BlockState state) {
        float[] m = mu[type.ordinal()];
        int id = Block.BLOCK_STATE_REGISTRY.getId(state);
        return id >= 0 && id < m.length ? m[id] : 0.0F;
    }

    /** Block diffusivity (conductance) for the type, 1 = air. */
    static float diffusivity(int typeOrdinal, BlockState state) {
        float[] d = diff[typeOrdinal];
        int id = Block.BLOCK_STATE_REGISTRY.getId(state);
        return id >= 0 && id < d.length ? d[id] : 1.0F;
    }

    /** Halbwertsschicht in Bloecken (Anzeige/Debug). */
    public static double halfValueLayer(RadiationType type, BlockState state) {
        if (!type.hasField) return 0.0D;
        float m = mu(type, state);
        return m > 0.0F ? Math.log(2.0D) / m : Double.POSITIVE_INFINITY;
    }
}

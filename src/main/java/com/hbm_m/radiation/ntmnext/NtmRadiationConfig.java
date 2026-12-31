// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Ported from NTM Next (com.hbm.config.RadiationConfig + group "radiation" from
// com.hbm.data.RadiationData), commit 3f9a261a.
//
// In the original, values come from the datapack registry "hbm:radiation_config". In this port,
// NtmRadiationDataLoader reads data/<ns>/ntm_radiation/config.json on server start and sets the
// fields here. The port's main toggles (enableRadiation/enableChunkRads/worldRadEffects/
// enableDebugLogging from ModClothConfig) are also respected.

package com.hbm_m.radiation.ntmnext;

import com.hbm_m.config.ModClothConfig;

/** Global parameters of the NTM-Next radiation system (defaults = original). */
public final class NtmRadiationConfig {

    /** Minimum density (RAD) at which radioactive fog can form. */
    static double fogRad = 100D;
    /** Average seconds between fog particles per active pocket (>= 1). */
    static double fogChance = 20D;
    /** World destruction (grass -> wasteland, leaves -> dead leaves) enabled. */
    static boolean worldRadEffects = true;
    /** Datapack toggle for the entire chunk radiation field. */
    static boolean enableChunkRads = true;
    /** Diffusion coefficient (blocks^2/s), > 0. */
    static double diffusivity = 10D;
    /** Half-life of the field in seconds, > 0. */
    static double halfLifeSeconds = 120D;
    /** Simulation step every n server ticks (original: RadiationConfig.radTickRate). */
    static int radTickRate = 1;

    // ------------------------------------------------------------------
    // Stage 2: Radiation types (index = RadiationType.ordinal(), field types only)
    // ------------------------------------------------------------------

    /** Weight per type in the RAD/s sum for players/Geiger counters (default 1 = HBM scale). */
    static final double[] typeWeight = {1.0D, 1.0D, 1.0D};
    /**
     * Half-life multiplier per type. Neutrons only exist while the source is active
     * (default 0.1 -> 12 s); gamma/beta from fallout persist longer (1.0 -> 120 s).
     */
    static final double[] halfLifeMult = {1.0D, 0.1D, 1.0D};
    /** Diffusion coefficient multiplier per type. */
    static final double[] diffusivityMult = {1.0D, 1.0D, 1.0D};
    /** Multiplier on all half-value layers in the shielding table per type (>1 = weaker shielding). */
    static final double[] hvlScale = {1.0D, 1.0D, 1.0D};
    /** Default mix (gamma, neutron, beta, alpha) for sources without a dedicated entry. */
    static final float[] defaultMix = {0.6F, 0.1F, 0.3F, 0.0F};
    /**
     * Fraction of the thresholds (fog 100 RAD, destruction 5 RAD) that a single type (weighted)
     * must reach. 0.5 = one type at half the threshold suffices (sum ~ like stage 1).
     */
    static double effectShare = 0.5D;

    // Near-field (inverse-square law + Beer-Lambert along the ray)
    static boolean nearEnabled = true;
    /** Range in blocks; contribution drops to 0 at the edge. */
    static int nearRadius = 8;
    /** Gain: contribution = gain * source rate * T / d^2 (minus boundary value). */
    static double nearGain = 8.0D;
    /** Maximum number of strongest sources per query. */
    static int nearMaxEmitters = 32;
    /** Cache duration per query position in ticks. */
    static int nearCacheTicks = 10;

    /**
     * Stage 3: length scale of wall attenuation in the field. 16 = a single layer in a section
     * attenuates flux by exactly 2^(-1/HVL); smaller = walls have weaker effect.
     */
    static double wallScale = 16.0D;

    // ------------------------------------------------------------------
    // Stufe 3: Kontamination (Index = ContaminationGroup.ordinal())
    // ------------------------------------------------------------------

    static boolean contaminationEnabled = true;
    /** Halbwertszeiten in Sekunden: SHORT 1 Spieltag, MEDIUM 14 Spieltage, LONG ~3 Spieljahre, EXOTIC 100 Tage. */
    static final double[] contamHalfLife = {1200.0D, 16800.0D, 1.0e8D, 120000.0D};
    /** Emission into the field per unit of contamination per second. */
    static final double[] contamEmission = {0.003D, 0.003D, 0.003D, 0.006D};
    /** Type mix (gamma, neutron, beta, alpha) per group; alpha does not enter the field. */
    static final float[][] contamMix = {
        {0.4F, 0.0F, 0.6F, 0.0F},
        {0.5F, 0.0F, 0.5F, 0.0F},
        {0.3F, 0.0F, 0.1F, 0.6F},
        {1.0F, 0.0F, 0.0F, 0.0F}
    };
    /** Fraction of one-off emissions retained as contamination (remainder goes directly into the field). */
    static double oneOffContaminationFraction = 0.5D;
    /** Distribution of fallout/air emissions across SHORT/MEDIUM/LONG/EXOTIC. */
    static final float[] falloutSplit = {0.70F, 0.25F, 0.05F, 0.0F};
    /** Decontamination: removed contamination per unit of decrementRad. */
    static double deconFactor = 1.0D;
    /** Contamination step every n ticks (emission is scaled up accordingly). */
    static int contamTickInterval = 20;

    // ------------------------------------------------------------------
    // Stage 4: weather (wind, rain, water) for contamination
    // ------------------------------------------------------------------

    /** Fraction of contamination from air emissions that starts airborne. */
    static double airborneFraction = 1.0D;
    /** Settling rate of airborne contamination (1/s); 1/120 = 2 min average in the air. */
    static double settleRate = 1.0D / 120.0D;

    static boolean windEnabled = true;
    /** Mean wind speed in blocks/s. */
    static double windBaseSpeed = 1.5D;
    /** Speed variation (+/- blocks/s). */
    static double windSpeedVariation = 1.0D;
    /** Direction drift timescale in seconds (1200 = approx. one in-game day). */
    static double windDirectionPeriod = 1200.0D;
    /** Gust strength (blocks/s), 0 = disabled. */
    static double gustStrength = 0.5D;
    static double gustPeriod = 30.0D;
    /** Maximum fraction of a section that advects per step (stability). */
    static double windMaxFraction = 0.5D;

    static boolean rainEnabled = true;
    /** Additional washout rate in rain (1/s). */
    static double washoutRate = 0.05D;
    /** Washout rate in snow (1/s). */
    static double snowWashoutRate = 0.02D;
    /** Multiplier during thunderstorms. */
    static double thunderMult = 1.5D;
    /** Runoff into depressions during rain. */
    static boolean runoffEnabled = true;
    /** Fraction of ground contamination per second that flows to the lowest neighboring surface. */
    static double runoffRate = 0.0005D;
    /** Minimum height difference (blocks) for runoff. */
    static int runoffMinDrop = 2;

    static boolean waterEnabled = true;
    /** Water depth (blocks) at or above which a column counts as a water body. */
    static int waterMinDepth = 2;
    /** Exchange rate between neighboring water body sections (1/s, toward equilibrium). */
    static double waterMixRate = 0.01D;
    /** Dilution in ocean biomes: half-life in seconds (2400 = 2 game days). */
    static double oceanDilutionHalfLife = 2400.0D;

    private NtmRadiationConfig() {}

    static void resetDefaults() {
        fogRad = 100D;
        fogChance = 20D;
        worldRadEffects = true;
        enableChunkRads = true;
        diffusivity = 10D;
        halfLifeSeconds = 120D;
        radTickRate = 1;
        typeWeight[0] = 1.0D;
        typeWeight[1] = 1.0D;
        typeWeight[2] = 1.0D;
        halfLifeMult[0] = 1.0D;
        halfLifeMult[1] = 0.1D;
        halfLifeMult[2] = 1.0D;
        diffusivityMult[0] = 1.0D;
        diffusivityMult[1] = 1.0D;
        diffusivityMult[2] = 1.0D;
        hvlScale[0] = 1.0D;
        hvlScale[1] = 1.0D;
        hvlScale[2] = 1.0D;
        defaultMix[0] = 0.6F;
        defaultMix[1] = 0.1F;
        defaultMix[2] = 0.3F;
        defaultMix[3] = 0.0F;
        effectShare = 0.5D;
        nearEnabled = true;
        nearRadius = 8;
        nearGain = 8.0D;
        nearMaxEmitters = 32;
        nearCacheTicks = 10;
        wallScale = 16.0D;
        contaminationEnabled = true;
        double[] hl = {1200.0D, 16800.0D, 1.0e8D, 120000.0D};
        System.arraycopy(hl, 0, contamHalfLife, 0, 4);
        double[] em = {0.003D, 0.003D, 0.003D, 0.006D};
        System.arraycopy(em, 0, contamEmission, 0, 4);
        float[][] mix = {
            {0.4F, 0.0F, 0.6F, 0.0F},
            {0.5F, 0.0F, 0.5F, 0.0F},
            {0.3F, 0.0F, 0.1F, 0.6F},
            {1.0F, 0.0F, 0.0F, 0.0F}
        };
        for (int i = 0; i < 4; i++) System.arraycopy(mix[i], 0, contamMix[i], 0, 4);
        oneOffContaminationFraction = 0.5D;
        float[] split = {0.70F, 0.25F, 0.05F, 0.0F};
        System.arraycopy(split, 0, falloutSplit, 0, 4);
        deconFactor = 1.0D;
        contamTickInterval = 20;
        airborneFraction = 1.0D;
        settleRate = 1.0D / 120.0D;
        windEnabled = true;
        windBaseSpeed = 1.5D;
        windSpeedVariation = 1.0D;
        windDirectionPeriod = 1200.0D;
        gustStrength = 0.5D;
        gustPeriod = 30.0D;
        windMaxFraction = 0.5D;
        rainEnabled = true;
        washoutRate = 0.05D;
        snowWashoutRate = 0.02D;
        thunderMult = 1.5D;
        runoffEnabled = true;
        runoffRate = 0.0005D;
        runoffMinDrop = 2;
        waterEnabled = true;
        waterMinDepth = 2;
        waterMixRate = 0.01D;
        oceanDilutionHalfLife = 2400.0D;
    }

    public static double typeWeight(RadiationType type) {
        return type.hasField ? typeWeight[type.ordinal()] : 0.0D;
    }

    /** Equivalent to RadiationData.ENABLE_CHUNK_RADS, plus the port's main toggles. */
    static boolean chunkRadsEnabled() {
        ModClothConfig c = ModClothConfig.get();
        return enableChunkRads && c.enableRadiation && c.enableChunkRads;
    }

    /** Equivalent to RadiationData.WORLD_RAD_EFFECTS, plus the port toggle worldRadEffects. */
    static boolean worldEffectsEnabled() {
        return worldRadEffects && ModClothConfig.get().worldRadEffects;
    }

    /** Matches RadiationConfig.enableDebugMode (profiling output in the log). */
    static boolean debug() {
        return ModClothConfig.get().enableDebugLogging;
    }

    public static double fogRad() {
        return fogRad;
    }

    public static double diffusivity() {
        return diffusivity;
    }

    public static double halfLifeSeconds() {
        return halfLifeSeconds;
    }

    public static int radTickRate() {
        return radTickRate;
    }
}

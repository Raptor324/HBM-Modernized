// Port-specific class (NTM Modernized): public query/write API of the NTM-Next field.

package com.hbm_m.radiation.ntmnext;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stable facade for code outside the package (Geiger counter, machines, later stages).
 * Call all methods on the server thread only. If the system is not active
 * ({@link #isActive()} == false), queries return 0 and writes are no-ops.
 *
 * <p>Stage 2: radiation species. The untyped methods use the mix of the block at the
 * position (or the default mix); the typed ones write/read exactly one species.
 */
public final class NtmRadiationApi {

    private NtmRadiationApi() {}

    /** Is the NTM-Next system running in this server run? */
    public static boolean isActive() {
        return RadiationSystemSelector.isAdvanced();
    }

    // ---------------- Abfragen ----------------

    /** Unweighted field sum of all radiation types (RAD) at the position. */
    public static double fieldAt(ServerLevel level, BlockPos pos) {
        return isActive() ? NtmRadiationSystem.getRadForCoord(level, pos) : 0.0D;
    }

    /** Field density of a species (RAD) at the position, without near-field. */
    public static double fieldAt(ServerLevel level, BlockPos pos, RadiationType type) {
        return isActive() ? NtmRadiationSystem.getRadForCoord(level, pos, type) : 0.0D;
    }

    /** Near-field of a species (RAD/s) at the position. */
    public static double nearFieldAt(ServerLevel level, BlockPos pos, RadiationType type) {
        if (!isActive() || !type.hasField) return 0.0D;
        return NtmRadiationSystem.nearFieldAt(level, pos)[type.ordinal()];
    }

    /** Weighted sum incl. near-field (what getRadiation/players see). */
    public static double totalAt(ServerLevel level, BlockPos pos) {
        return isActive() ? NtmRadiationSystem.totalAt(level, pos, true) : 0.0D;
    }

    /** Dose rate including dimension background radiation. */
    public static double doseAt(ServerLevel level, BlockPos pos) {
        return isActive() ? NtmRadiationSystem.doseAt(level, pos) : 0.0D;
    }

    /** Background radiation of the dimension (radiation settings). */
    public static double ambient(ServerLevel level) {
        return isActive() ? NtmRadiationSystem.ambientRad(level) : 0.0D;
    }

    // ---------------- Schreiben ----------------

    /** One-off additive entry, mix from the block at the position. */
    public static void add(ServerLevel level, BlockPos pos, double amount) {
        if (isActive()) NtmRadiationSystem.incrementRad(level, pos, amount);
    }

    /** Additive entry of a single species. */
    public static void add(ServerLevel level, BlockPos pos, RadiationType type, double amount) {
        if (isActive() && type.hasField)
            NtmRadiationSystem.incrementRad(level, pos, amount, SourceMixTable.single(type));
    }

    /** Additive entry with custom mix (gamma, neutron, beta, alpha; normalized). */
    public static void add(ServerLevel level, BlockPos pos, double amount, float[] mix) {
        if (isActive())
            NtmRadiationSystem.incrementRad(level, pos, amount, SourceMixTable.normalize(mix));
    }

    /** Saturating emission (rate toward saturation value), mix from the block. */
    public static void emit(ServerLevel level, BlockPos pos, double emission, double saturation) {
        if (isActive()) NtmRadiationSystem.incrementRad(level, pos, emission, saturation);
    }

    /** Saturating emission of a single species. */
    public static void emit(
            ServerLevel level, BlockPos pos, RadiationType type, double emission, double saturation) {
        if (isActive() && type.hasField)
            NtmRadiationSystem.emitRad(level, pos, emission, saturation, SourceMixTable.single(type));
    }

    /** Set density at the position (mix from the block). */
    public static void set(ServerLevel level, BlockPos pos, double amount) {
        if (isActive()) NtmRadiationSystem.setRadForCoord(level, pos, amount);
    }

    /** Set density of a species. */
    public static void set(ServerLevel level, BlockPos pos, RadiationType type, double amount) {
        if (isActive()) NtmRadiationSystem.setRadForCoord(level, pos, type, amount);
    }

    // ---------------- Kontamination (Stufe 3) ----------------

    /** Deposit radioactive material of a group at location (unit: RAD-equivalent amount). */
    public static void contaminate(ServerLevel level, BlockPos pos, ContaminationGroup group, double amount) {
        if (isActive()) NtmRadiationSystem.contaminate(level, pos, group, amount);
    }

    /** Deposit airborne contamination (transported by wind, settles down). */
    public static void contaminateAirborne(ServerLevel level, BlockPos pos, ContaminationGroup group, double amount) {
        if (isActive()) NtmRadiationSystem.contaminateAirborne(level, pos, group, amount);
    }

    /** Airborne fraction of a group in the section of pos. */
    public static double airborneAt(ServerLevel level, BlockPos pos, ContaminationGroup group) {
        return isActive() ? NtmRadiationSystem.airborneAt(level, pos, group) : 0.0D;
    }

    /** Wind vector (blocks/s, {vx, vz}) of the dimension. */
    public static double[] wind(ServerLevel level) {
        return WindModel.velocity(level);
    }

    /** Contamination of a group (ground + airborne) in the section of pos. */
    public static double contaminationAt(ServerLevel level, BlockPos pos, ContaminationGroup group) {
        return isActive() ? NtmRadiationSystem.contaminationAt(level, pos, group) : 0.0D;
    }

    /** Sum of all groups in the section of pos. */
    public static double contaminationAt(ServerLevel level, BlockPos pos) {
        if (!isActive()) return 0.0D;
        double s = 0.0D;
        for (ContaminationGroup g : ContaminationGroup.values())
            s += NtmRadiationSystem.contaminationAt(level, pos, g);
        return s;
    }

    /** Remove {@code fraction} (0..1) of contamination in the cube with radius. */
    public static int decontaminate(ServerLevel level, BlockPos pos, int radius, double fraction) {
        return isActive() ? NtmRadiationSystem.decontaminate(level, pos, radius, fraction) : 0;
    }

    /**
     * Alpha hazard at location (for later inhalation): LONG contamination of the section times alpha fraction
     * of the group. Intentionally not hooked up to the player side in stage 3.
     */
    public static double alphaHazardAt(ServerLevel level, BlockPos pos) {
        if (!isActive()) return 0.0D;
        int g = ContaminationGroup.LONG.ordinal();
        return NtmRadiationSystem.contaminationAt(level, pos, ContaminationGroup.LONG)
                * NtmRadiationConfig.contamMix[g][RadiationType.ALPHA.ordinal()];
    }

    /** Seconds until the section's contamination halves (mixed groups). */
    public static double contaminationHalvingSeconds(ServerLevel level, BlockPos pos) {
        return isActive() ? NtmRadiationSystem.contaminationHalvingSeconds(level, pos) : Double.POSITIVE_INFINITY;
    }

    // ---------------- Material ----------------

    /** Is the block (in any state) registered as full shielding (separate pocket)? */
    public static boolean isShielding(Block block) {
        for (var state : block.getStateDefinition().getPossibleStates()) {
            if (RadiationShielding.isResistant(state)) return true;
        }
        return false;
    }

    /** Half-value layer (blocks) of the state for the species; infinite = no attenuation. */
    public static double halfValueLayer(BlockState state, RadiationType type) {
        return RadiationShieldingTable.halfValueLayer(type, state);
    }

    /** Radiation type mix of a source block (gamma, neutron, beta, alpha). Copy. */
    public static float[] sourceMix(BlockState state) {
        return SourceMixTable.mixFor(state).clone();
    }
}

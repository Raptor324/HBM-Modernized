package com.hbm_m.compat.sbw;

import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.trait.FT_Combustible;
import com.hbm_m.inventory.fluid.trait.FluidTraitSimple;

import net.minecraft.util.Mth;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Classifies NTM {@link Fluid}s for {@link Brdm2Entity}: determines whether a fluid is accepted
 * by the BRDM-2 internal combustion engine and computes its driving/consumption/exhaust profile.
 * <p>Must NOT import {@code com.atsuishio.superbwarfare.*}.</p>
 */
public final class BrdmFuelRegistry {

    /** Tank capacity in mB (16,000 mB = 1 barrel / 16 canisters). */
    public static final int TANK_CAPACITY = 16_000;

    /** Leftover dregs below this threshold (1 canister) are flushed when manually pouring another valid fuel. */
    public static final int AUTO_FLUSH_THRESHOLD = 1_000;

    /**
     * Base mB drained per 1 SBW energy unit at 1.0x consumption.
     * At EnergyCostRate=80 (full throttle), 80 * 0.00625 = 0.5 mB/tick (10 mB/s -> ~26.7 min on 16,000 mB).
     */
    public static final double BASE_MB_PER_ENERGY_UNIT = 0.00625D;

    private static final double DIESEL_HE_PER_BUCKET = 1_370_000.0D;

    private BrdmFuelRegistry() { }

    public enum ExhaustStyle {
        HEAVY_SMOKE,
        STANDARD,
        CLEAN,
        NITAN,
        BALEFIRE
    }

    public enum RejectReason {
        NOT_FUEL("message.hbm_m.brdm.reject.not_fuel"),
        AVIATION("message.hbm_m.brdm.reject.aviation"),
        GASEOUS("message.hbm_m.brdm.reject.gaseous"),
        TOO_HEAVY("message.hbm_m.brdm.reject.too_heavy"),
        UNSUPPORTED_LPG("message.hbm_m.brdm.reject.lpg"),
        HAZARDOUS("message.hbm_m.brdm.reject.hazardous");

        private final String translationKey;

        RejectReason(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return translationKey;
        }
    }

    public record FuelProfile(
            float speedMult,
            float accelMult,
            double consumptionMult,
            ExhaustStyle exhaustStyle,
            boolean isBalefire,
            int hudBarColorRgb
    ) {
        public static final FuelProfile DEFAULT = new FuelProfile(
                1.0F, 1.0F, 1.0D, ExhaustStyle.STANDARD, false, 0xFFFFD000);
    }

    public record Resolution(@Nullable FuelProfile profile, @Nullable RejectReason rejectReason) {
        public boolean isAccepted() {
            return profile != null;
        }
    }

    public static Resolution resolve(@Nullable Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return new Resolution(null, RejectReason.NOT_FUEL);
        }

        FT_Combustible combustible = FluidType.getTrait(fluid, FT_Combustible.class);
        if (combustible == null) {
            return new Resolution(null, RejectReason.NOT_FUEL);
        }

        // Special extreme fuel: Balefire is hot & corrosive in NTM, but explicitly allowed as a high-risk/high-reward fuel.
        if (fluid == ModFluids.BALEFIRE.getSource()) {
            return new Resolution(
                    new FuelProfile(1.70F, 1.65F, 0.10D, ExhaustStyle.BALEFIRE, true, 0xFFFF6A00),
                    null);
        }

        if (fluid == ModFluids.LPG.getSource()) {
            return new Resolution(null, RejectReason.UNSUPPORTED_LPG);
        }

        FT_Combustible.FuelGrade grade = combustible.getGrade();
        switch (grade) {
            case AERO:
                return new Resolution(null, RejectReason.AVIATION);
            case GAS:
                return new Resolution(null, RejectReason.GASEOUS);
            case LOW:
                return new Resolution(null, RejectReason.TOO_HEAVY);
            case MEDIUM:
            case HIGH:
                break;
        }

        // Reject gaseous / cryogenic fuels that happen to carry FuelGrade.HIGH (e.g. DEUTERIUM, TRITIUM, HYDROGEN).
        if (!FluidType.hasTrait(fluid, FluidTraitSimple.FT_Liquid.class)
                || FluidType.hasTrait(fluid, FluidTraitSimple.FT_Gaseous.class)
                || FluidType.hasTrait(fluid, FluidTraitSimple.FT_Gaseous_ART.class)) {
            return new Resolution(null, RejectReason.GASEOUS);
        }

        FluidType type = FluidType.forFluid(fluid);
        if (type.isHot() || type.isCorrosive()) {
            return new Resolution(null, RejectReason.HAZARDOUS);
        }

        long hePerBucket = Math.max(1L, combustible.getCombustionEnergy());
        double rawRatio = DIESEL_HE_PER_BUCKET / hePerBucket;
        if (grade == FT_Combustible.FuelGrade.MEDIUM) {
            rawRatio *= 1.35D;
        }
        double consumptionMult = Mth.clamp(rawRatio, 0.12D, 2.50D);

        if (fluid == ModFluids.NITAN.getSource()) {
            return new Resolution(
                    new FuelProfile(1.42F, 1.45F, 0.12D, ExhaustStyle.NITAN, false, 0xFFFFD000),
                    null);
        }

        if (grade == FT_Combustible.FuelGrade.MEDIUM) {
            return new Resolution(
                    new FuelProfile(0.82F, 0.78F, consumptionMult, ExhaustStyle.HEAVY_SMOKE, false, 0xFFD4A017),
                    null);
        }

        if (isReformate(fluid)) {
            return new Resolution(
                    new FuelProfile(1.18F, 1.20F, consumptionMult, ExhaustStyle.CLEAN, false, 0xFFFFD000),
                    null);
        }

        if (isGasoline(fluid)) {
            return new Resolution(
                    new FuelProfile(1.12F, 1.18F, consumptionMult, ExhaustStyle.CLEAN, false, 0xFFFFD000),
                    null);
        }

        return new Resolution(
                new FuelProfile(1.00F, 1.00F, consumptionMult, ExhaustStyle.STANDARD, false, 0xFFFFD000),
                null);
    }

    private static boolean isReformate(Fluid fluid) {
        return Set.of(
                ModFluids.DIESEL_REFORM.getSource(),
                ModFluids.DIESEL_CRACK_REFORM.getSource(),
                ModFluids.REFORMATE.getSource(),
                ModFluids.XYLENE.getSource()
        ).contains(fluid);
    }

    private static boolean isGasoline(Fluid fluid) {
        return fluid == ModFluids.GASOLINE.getSource()
                || fluid == ModFluids.GASOLINE_LEADED.getSource();
    }
}

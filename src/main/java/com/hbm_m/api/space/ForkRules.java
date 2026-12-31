package com.hbm_m.api.space;

/**
 * Space API (user decision E1-E17, 2026-10-12): deviations of the NTM Space fork that also change gameplay on
 * Earth (balance, cosmetics, potions, multiblock placement ...). They apply <b>only when the addon is installed</b>:
 * the default {@link #MASTER} everywhere provides NTM Master behavior (= NTM Modernized as before).
 *
 * <p>The addon sets its implementation once in the mod constructor via {@link SpaceApi#setForkRules(ForkRules)}.
 * HBM queries the rules via {@link SpaceApi#fork()} or the shorthand {@link SpaceApi#forkActive()}.
 */
public interface ForkRules {

    /** NTM Master (HBM without addon). */
    ForkRules MASTER = new ForkRules() { };

    /**
     * true = all fork deviations E2-E17 are active (jetpack/DNT, pressurized drums, coke powder, siege loot,
     * Watz output, wall/ceiling placement, balance, damaged turbine repair, cosmetics, potions,
     * Schrabidic Acid/Tom, radiation immunity, teleporter N-mass ...).
     */
    default boolean active() {
        return false;
    }

    /**
     * E1, Original {@code GeneralConfig.enableUnavoidableGravity} (fork config "1.45_enableUnavoidableGravity",
     * default true): {@code TiltType.UNAVOIDABLE} (Big-Ass Tank) tilts without a foundation only if true. Master: always.
     */
    default boolean unavoidableGravity() {
        return true;
    }

    /**
     * E4, Original {@code TileEntityDiFurnace.getItemPower}: extra fuel values from the fork for items unknown to
     * HBM ({@code powder_coke} = 400). Only called when HBM itself returns 0. Master: 0.
     */
    default int blastFurnaceFuel(net.minecraft.world.item.ItemStack stack) {
        return 0;
    }

    /**
     * E8, Original {@code RotaryFurnaceRecipes}: gunmetal from 3 copper + 1 <b>zinc</b> instead of aluminum. Zinc exists only
     * in the addon - it provides its material here. null (Master) = aluminum.
     */
    @org.jetbrains.annotations.Nullable
    default com.hbm_m.inventory.material.NTMMaterial gunmetalZinc() {
        return null;
    }

    /**
     * E11, Original {@code TileEntityMachineShredder.canProcess}: a "Gwen" bobblehead (addon item) in the input
     * blows up the shredder. Master: never.
     */
    default boolean shredderExplodes(net.minecraft.world.item.ItemStack stack) {
        return false;
    }

    /**
     * E16, Original {@code TileEntityMachineTeleporter}: tank fluid (N-mass, addon fluid) - each dimension change
     * costs 100 mB. null (Master) = no tank, teleporter as before.
     */
    @org.jetbrains.annotations.Nullable
    default net.minecraft.world.level.material.Fluid teleporterFluid() {
        return null;
    }
}

package com.hbm_m.api.space;

import com.hbm_m.blockentity.machines.MachineLpw2BlockEntity;
import com.hbm_m.inventory.fluid.tank.FluidTank;

/**
 * Space API (W-R6B-1): turns HBM's {@code machine_lpw2} (Master state: decoration without logic) into NTM Space's
 * station thruster ({@code TileEntityMachineLPW2 implements IPropulsion, IFluidStandardReceiver}). Default = deco as before.
 *
 * <p>With {@link #active()} == true, 1:1 Space {@code MachineLPW2} applies: {@code getOffset 9}, {@code getDirModified =
 * dir.getRotation(DOWN)} (facing rotated clockwise), port cells ({@code makeExtra}) at
 * {@code +-dir*3 - rot}, y+3; the block entity ticks and accepts fluids into {@link #createTanks()}
 * through these cells; the renderer animates via {@code lastTime/time} instead of world time.
 * <b>Must be set in the addon mod constructor</b> ({@link SpaceApi#setLpw2Hooks}) - the block structure is fixed
 * during block registration.
 */
public interface Lpw2Hooks {

    Lpw2Hooks DEFAULT = new Lpw2Hooks() { };

    /** true = Space-Triebwerk (Struktur, Ticker, Tanks, Animation); false = HBM-Deko. */
    default boolean active() {
        return false;
    }

    /** Tanks of a new block entity (Space: {@code KEROSENE_REFORM} + {@code OXYGEN}, 256,000 mB each). */
    default FluidTank[] createTanks() {
        return new FluidTank[0];
    }

    /** Server tick (active only): burn, thrust, subscribe ports, sync via {@code be.markForSync()}. */
    default void serverTick(MachineLpw2BlockEntity be) { }

    /**
     * Client tick (active only): Space animation ({@code speed}, {@code lastTime = time; time += speed}), sound, exhaust.
     */
    default void clientTick(MachineLpw2BlockEntity be) { }

    /**
     * W-R9B4-1: block entity removed or chunk unloaded (Original {@code invalidate/onChunkUnload ->
     * unregisterPropulsion}). Only called when {@link #active()}.
     */
    default void onRemoved(MachineLpw2BlockEntity be) { }

    /**
     * W-R9B4-2: block translation key when active (Space: "LPW-2 Station Thruster"); null = HBM name.
     */
    default String descriptionId() {
        return null;
    }
}

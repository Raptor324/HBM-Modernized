package com.hbm_m.block.machines.pile;

import net.minecraft.util.StringRepresentable;

/**
 * 1:1 port of the nine metadata values of {@code BlockPile} (1.7.10), represented here as a
 * blockstate property.
 *
 * <p>The order matches the original's metadata numbers ({@code META_DUMMY = 0} to
 * {@code META_EDGE = 8}), so the pile layout can be compared line by line.</p>
 */
public enum PileBlockType implements StringRepresentable {

    /** Dummy block - makes up most of the pile. */
    DUMMY("dummy"),
    /** The core; exactly one per pile, running the simulation. */
    CORE("core"),
    /** Middle section of a channel, prevents intersections. */
    CHANNEL("channel"),
    /** Start of a fuel channel. */
    FUEL_IN("fuel_in"),
    /** End of a fuel channel. */
    FUEL_OUT("fuel_out"),
    /** Start of a ventilation channel. */
    AIR_IN("air_in"),
    /** End of a ventilation channel. */
    AIR_OUT("air_out"),
    /** Control rod channel - start and end look the same. */
    CONTROL("control"),
    /** Edge of the cube; drilling is not allowed here. */
    EDGE("edge");

    private final String name;

    PileBlockType(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}

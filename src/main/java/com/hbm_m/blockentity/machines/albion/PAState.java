package com.hbm_m.blockentity.machines.albion;

/**
 * 1:1 port of {@code TileEntityPASource.PAState} (1.7.10): the beam state as displayed by the
 * source. The color matches the original.
 */
public enum PAState {

    /** No particle in flight. */
    IDLE(0x8080ff),
    /** Running normally. */
    RUNNING(0xffff00),
    /** Recipe completed. */
    SUCCESS(0x00ff00),
    /** Paused because the beam entered unloaded chunks. */
    PAUSE_UNLOADED(0x808080),
    /** Crash due to excessive defocus. */
    CRASH_DEFOCUS(0xff0000),
    /** Crash because the beam left the track. */
    CRASH_DERAIL(0xff0000),
    /** Crash because a component was hit from the wrong side. */
    CRASH_CANNOT_ENTER(0xff0000),
    /** Crash due to lack of cooling. */
    CRASH_NOCOOL(0xff0000),
    /** Crash due to insufficient power. */
    CRASH_NOPOWER(0xff0000),
    /** Crash because no coil is installed in a quadrupole or dipole. */
    CRASH_NOCOIL(0xff0000),
    /** Crash because momentum exceeds the coil rating. */
    CRASH_OVERSPEED(0xff0000),
    /** Crash because the recipe requires higher momentum. */
    CRASH_UNDERSPEED(0xff0000),
    /** Crash because no recipe matches. */
    CRASH_NORECIPE(0xff0000);

    public final int color;

    PAState(int color) {
        this.color = color;
    }

    public boolean isCrash() {
        return name().startsWith("CRASH_");
    }
}

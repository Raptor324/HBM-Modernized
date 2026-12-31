package com.hbm_m.block.machines.icf;

import net.minecraft.util.StringRepresentable;

/**
 * 1:1 port of {@code BlockICFLaserComponent.EnumICFPart} (1.7.10): the six components of the
 * laser assembly.
 *
 * <p>The order matches the original's metadata values, because the phantom block stores them that
 * way.</p>
 *
 * <p><b>Deviation:</b> in the original these are six metadata values of <b>one</b> block. In 1.20
 * item metadata no longer exists for this, so this port registers six separate blocks - this enum
 * ties them together.</p>
 */
public enum ICFLaserPart implements StringRepresentable {

    /** Casing. Terminates the search as part of the outer shell. */
    CASING("casing"),
    /** Port. Like the casing, but accepts power into the network. */
    PORT("port"),
    /** Laser cell. Must lie in a straight line away from the controller. */
    CELL("cell"),
    /** Emitter. Only counts when adjacent to a valid cell. */
    EMITTER("emitter"),
    /** Capacitor. Only counts next to a valid emitter; determines storage capacity. */
    CAPACITOR("capacitor"),
    /** Turbocharger. Only counts next to a valid capacitor; boosts output further. */
    TURBO("turbocharger");

    private final String name;

    ICFLaserPart(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    /** true if the part belongs to the outer shell and the search terminates there. */
    public boolean isCasing() {
        return this == CASING || this == PORT;
    }
}

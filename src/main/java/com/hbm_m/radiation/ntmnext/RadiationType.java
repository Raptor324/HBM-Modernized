// Port-specific class (NTM Modernized), Stage 2 of the NTM-Next radiation system.

package com.hbm_m.radiation.ntmnext;

import java.util.Locale;
import javax.annotation.Nullable;

/**
 * Radiation types. GAMMA, NEUTRON, and BETA each have their own diffusion field (separate
 * WorldRadiationData per dimension). ALPHA has no field: alpha fractions in the source mix are
 * discarded in Stage 2 and reserved for the contamination layer (Stage 3).
 */
public enum RadiationType {
    GAMMA(true),
    NEUTRON(true),
    BETA(true),
    ALPHA(false);

    /** Arten mit eigenem Feld, Index = ordinal(). */
    public static final RadiationType[] FIELD_TYPES = {GAMMA, NEUTRON, BETA};

    public static final int FIELD_COUNT = FIELD_TYPES.length;

    /** All types incl. ALPHA (length of the mix arrays). */
    public static final int MIX_COUNT = values().length;

    public final boolean hasField;
    public final String id;

    RadiationType(boolean hasField) {
        this.hasField = hasField;
        this.id = name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static RadiationType byId(String id) {
        for (RadiationType t : values()) if (t.id.equals(id)) return t;
        return null;
    }
}

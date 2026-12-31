// Port-specific class (NTM Modernized), stage 3 of the NTM-Next radiation system.

package com.hbm_m.radiation.ntmnext;

import java.util.Locale;
import javax.annotation.Nullable;

/**
 * Contamination isotope groups (radioactive material at location). Half-lives and species mix
 * are in {@link NtmRadiationConfig} (config.json, "contamination" block).
 * <ul>
 *   <li>SHORT: I-131-like, default 1 in-game day; fresh fallout is initially very hot.</li>
 *   <li>MEDIUM: Cs-137/Sr-90-like, default 14 in-game days.</li>
 *   <li>LONG: Pu/U/Am-like, practically permanent; main source of alpha hazard.</li>
 *   <li>EXOTIC: Schrabidium/Balefire, pure gamma, double emission, 100 in-game days.</li>
 * </ul>
 */
public enum ContaminationGroup {
    SHORT,
    MEDIUM,
    LONG,
    EXOTIC;

    public static final int COUNT = values().length;

    public final String id = name().toLowerCase(Locale.ROOT);

    @Nullable
    public static ContaminationGroup byId(String id) {
        for (ContaminationGroup g : values()) if (g.id.equals(id)) return g;
        return null;
    }
}

// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Ported from NTM Next (com.hbm.handler.radiation.RadiationDiffusivity), commit 3f9a261a.
// Stage 2: block diffusivity per radiation type comes from RadiationShieldingTable
// (half-value layers, D = exp(-mu)); the original's JSON group "rad_diffusivity" has been
// folded into it. Edge/decay formulas unchanged.

package com.hbm_m.radiation.ntmnext;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Block-dependent diffusivity per radiation type (1.0 = air). */
public final class RadiationDiffusivity {

    public static final float NEUTRAL = 1.0F;

    public static final float MIN = 0.01F, MAX = 1.50F;

    private RadiationDiffusivity() {}

    static float of(RadiationType type, BlockState state) {
        return RadiationShieldingTable.diffusivity(type.ordinal(), state);
    }

    static boolean isTrivial() {
        return !RadiationShieldingTable.isLoaded();
    }

    static boolean transportEnabled(ServerLevel level) {
        return RadiationSettings.forLevel(level).diffusivityTransport().orElse(!isTrivial());
    }

    static float clamp(float value) {
        if (!Float.isFinite(value)) return MIN;
        return Math.min(Math.max(value, MIN), MAX);
    }

    /** Effective edge diffusivity of two cells (series connection, harmonically weighted). */
    static double edge(double lenA, double diffA, double lenB, double diffB) {
        if (!(diffA > 0.0D) || !(diffB > 0.0D)) return 0.0D;
        double denom = (lenA / diffA) + (lenB / diffB);
        double lenSum = lenA + lenB;
        if (!(denom > 0.0D)
                || !(lenSum > 0.0D)
                || !Double.isFinite(denom)
                || !Double.isFinite(lenSum)) {
            return 0.0D;
        }
        return lenSum / denom;
    }

    static double decay(double k) {
        if (!(k > 0.0D) || !Double.isFinite(k)) return 1.0D;
        if (k >= 700.0D) return 0.0D;
        return Math.exp(-k);
    }
}

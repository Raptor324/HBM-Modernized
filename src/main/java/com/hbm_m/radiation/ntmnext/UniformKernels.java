// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Port from NTM Next (UniformDecay, UniformDecayScalar, UniformExchange, UniformExchangeScalar),
// commit 3f9a261a. Only the scalar variants (Java fallback); the Vector API variants
// (jdk.incubator.vector) are intentionally not ported.

package com.hbm_m.radiation.ntmnext;

/** Compute kernels for chunks whose sections are all "uniform" (without shielding). */
final class UniformKernels {

    static final int CHANGED = 0;
    static final int ZEROED = 1;
    static final int FOG = 2;
    static final int DESTROY = 3;

    private UniformKernels() {}

    /**
     * Zerfall {@code n} uniformer Sektionen ab {@code off}. Ergebnis-Bitmasken in {@code out}
     * (CHANGED, ZEROED, FOG, DESTROY; Bit i = Sektion off+i).
     */
    static void decay(
            double[] uniform,
            int off,
            int n,
            double retention,
            double minBound,
            double fogRad,
            double destroyRad,
            long[] out) {
        long changed = 0L, zeroed = 0L, fog = 0L, destroy = 0L;
        for (int i = 0; i < n; i++) {
            double prev = uniform[off + i];
            double next = NtmRadiationSystem.sanitize(prev * retention, minBound);
            if (next != prev) {
                uniform[off + i] = next;
                changed |= 1L << i;
            }
            if (next == 0.0D) {
                zeroed |= 1L << i;
            } else {
                if (next > fogRad) fog |= 1L << i;
                if (next >= destroyRad) destroy |= 1L << i;
            }
        }
        out[CHANGED] = changed;
        out[ZEROED] = zeroed;
        out[FOG] = fog;
        out[DESTROY] = destroy;
    }

    /** Exact exchange of two uniform columns (X/Z neighbors). Returns: changed bits. */
    static long exchange(double[] uniform, int offA, int offB, int n, double uuE) {
        long changed = 0L;
        for (int i = 0; i < n; i++) {
            if (NtmRadiationSystem.exchangeUniExactXZ(uniform, offA + i, offB + i, uuE))
                changed |= 1L << i;
        }
        return changed;
    }
}

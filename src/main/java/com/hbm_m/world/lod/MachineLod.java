package com.hbm_m.world.lod;

/** Shared build switch for machine LOD, independent of terrain and particle rendering. */
public final class MachineLod {
    // TODO: Require server-approved subscriptions, complete snapshots, bounded caches
    // and reliable VBO invalidation before enabling machine LOD on either side.
    public static final boolean ENABLED = false;

    private MachineLod() {}
}

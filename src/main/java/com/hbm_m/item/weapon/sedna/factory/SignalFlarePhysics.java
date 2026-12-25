package com.hbm_m.item.weapon.sedna.factory;

import net.minecraft.world.phys.Vec3;

/**
 * Shared deterministic flight physics for signal flares ({@code g26_flare*}):
 * high-velocity ballistic ascent followed by a slow parachute-like descent after apex.
 * Used identically by server {@code EntityBulletBaseMK4} and client {@code SignalFlareNT}.
 */
public final class SignalFlarePhysics {

    public static final float FLARE_VELOCITY = 4.2F;
    public static final double FLARE_GRAVITY = 0.010D;
    public static final int FLARE_LIFETIME_TICKS = 880; // ~44 seconds

    /** Horizontal damping per tick once the flare enters parachute descent (after apex). */
    public static final double PARACHUTE_HORIZ_DRAG = 0.90D;
    /** Terminal downward motion component (multiplied by FLARE_VELOCITY -> ~0.059 blocks/tick). */
    public static final double PARACHUTE_MAX_FALL_MOTION = -0.014D;

    private SignalFlarePhysics() {}

    /**
     * Applies post-apex parachute damping to a flare's raw motion vector (before {@code motionMult}).
     * Returns the updated motion vector.
     */
    public static Vec3 applyParachuteStep(double mx, double my, double mz, int tickCount) {
        if (tickCount > 8 && my <= 0.0D) {
            double nmx = mx * PARACHUTE_HORIZ_DRAG;
            double nmz = mz * PARACHUTE_HORIZ_DRAG;
            double nmy = Math.max(my, PARACHUTE_MAX_FALL_MOTION);
            return new Vec3(nmx, nmy, nmz);
        }
        return new Vec3(mx, my, mz);
    }
}

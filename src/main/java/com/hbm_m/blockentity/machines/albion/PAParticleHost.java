package com.hbm_m.blockentity.machines.albion;

/**
 * What a {@link Particle} needs from its source. In the original, the particle calls directly into
 * {@code TileEntityPASource}; here a narrow interface sits in between so the particle class does
 * not need to know about the source.
 */
public interface PAParticleHost {

    /** Reports the new state - crash reason or success. */
    void updateState(PAState state);

    /** Records the last measured momentum for display. */
    void setLastSpeed(int momentum);
}

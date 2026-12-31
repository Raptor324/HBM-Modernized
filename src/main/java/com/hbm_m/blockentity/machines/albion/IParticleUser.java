package com.hbm_m.blockentity.machines.albion;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 1:1 port of {@code IParticleUser} (1.7.10): every component of the beamline.
 *
 * <p>The flow per step is always the same: the source queries {@link #canParticleEnter}, lets
 * the component act on the particle via {@link #onEnter}, and retrieves the next position with
 * {@link #getExitPos}.</p>
 */
public interface IParticleUser {

    /**
     * May the particle enter here? Checks whether it arrives from the right direction and from the
     * right neighbor position.
     */
    boolean canParticleEnter(Particle particle, Direction dir, int x, int y, int z);

    /** Acts on the particle - momentum, defocus, energy consumption, crashes. */
    void onEnter(Particle particle, Direction dir);

    /** Where the particle jumps next; {@code null} leaves it stationary. */
    BlockPos getExitPos(Particle particle);
}

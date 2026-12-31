package com.hbm_m.interfaces;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * Port of 1.7.10 {@code api.hbm.block.ILaserable}: contract for blocks/BlockEntities that can be
 * hit by a core emitter laser beam (see {@code TileEntityCoreEmitter} in the original,
 * which searches for targets of this type via raytrace along its FACING direction).
 * <p>
 * As in the original, the DFC core is not an {@code ILaserable}: the emitter calls {@code burn(...)} on it and the
 * beam continues (see {@code MachineCoreEmitterBlockEntity#fireBeam}).
 */
public interface ILaserable {

    /**
     * Called by the Core Emitter when its beam hits this position.
     *
     * @param level         Server-side level.
     * @param pos           Position of this target.
     * @param energy        Transferred energy amount (already reduced by transmission loss).
     * @param beamDirection Direction in which the beam travels (= emitter FACING).
     * @return true if the energy was accepted (beam stops here); false if the target
     *         refuses acceptance (e.g. wrong orientation) - the beam then treats the target
     *         as an ordinary opaque obstacle.
     */
    boolean addLaserEnergy(Level level, BlockPos pos, long energy, Direction beamDirection);
}

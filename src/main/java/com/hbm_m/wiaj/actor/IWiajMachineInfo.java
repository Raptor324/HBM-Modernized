package com.hbm_m.wiaj.actor;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A tile actor renderer that can name the block its machine stands for. The layout verifier
 * ({@code WiajLayoutVerifier}) uses it to get the machine's multiblock footprint without
 * rendering anything. Optional: renderers that do not implement it get no footprint checks.
 */
public interface IWiajMachineInfo {

	/** The machine's block state for the actor's facing - must not create render state. */
	BlockState machineState(Direction facing);

	/** Whether this machine must rest on a solid floor or another machine directly below it. */
	default boolean requiresGroundSupport() {
		return true;
	}

	/** Whether this machine is a focal subject for camera framing and UI occlusion checks. */
	default boolean isFocal() {
		return true;
	}
}

package com.hbm_m.platform.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** [26.x] {@code BlockPos#getCenter()} from 1.21.1. Interface injection on {@code BlockPos} + {@code BlockPosLegacyHooksMixin}. */
public interface LegacyBlockPosHooks {

	default Vec3 getCenter() {
		return Vec3.atCenterOf((BlockPos) (Object) this);
	}
}

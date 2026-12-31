package com.hbm_m.platform.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * [26.x] Recreation of {@code net.minecraft.world.entity.FlyingMob} (removed in 26.x; Ghast & Co. inherit directly from
 * {@link Mob} and fly via {@code travelFlying}). Behavior as in 1.21.1: no fall damage, not climbable,
 * flight movement with air friction. Stonecutter redirects the import (rule {@code mc26_flying_mob}).
 */
public abstract class FlyingMob extends Mob {

	protected FlyingMob(EntityType<? extends FlyingMob> type, Level level) {
		super(type, level);
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
	}

	@Override
	public void travel(Vec3 travelVector) {
		this.travelFlying(travelVector, 0.02F);
	}

	@Override
	public boolean onClimbable() {
		return false;
	}
}

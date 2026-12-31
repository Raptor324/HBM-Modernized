package com.hbm_m.platform.legacy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * [26.x] Base class for mod entities that inherit directly from {@link Entity} in 1.21.1 (rule {@code mc26_legacy_entity}).
 *
 * <p>Implements the new abstract methods introduced in 26.x. Save data continues to go through the legacy
 * {@code CompoundTag} overrides ({@link LegacyEntitySaveData}); the {@code ValueInput} part stays empty here.
 */
// With spaces in the name: "extends Entity {" / "extends net.minecraft.world.entity.Entity {" would otherwise
// be matched by the rules mc26_legacy_entity(_fq).
public abstract class LegacyEntity extends net.minecraft.world.entity. Entity {

	protected LegacyEntity(EntityType<?> type, Level level) {
		super(type, level);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}

	/** Like {@code Entity#hurt} in 1.21.1 without override: no damage. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}
}

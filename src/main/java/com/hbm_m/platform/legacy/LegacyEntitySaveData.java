package com.hbm_m.platform.legacy;

import net.minecraft.nbt.CompoundTag;

/**
 * [26.x] Legacy entity save hooks using {@link CompoundTag} (1.21.1). Since 1.21.6 they use
 * {@code ValueInput}/{@code ValueOutput}.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on
 * {@code Entity}; at runtime, {@link com.hbm_m.platform.legacy.mixin.EntityLegacySaveDataMixin} attaches it and calls it
 * at the end of {@code Entity#load}/{@code Entity#saveWithoutId} with the full entity tag (same format
 * as 1.21.1, keeping old worlds readable). {@code super.readAdditionalSaveData(tag)} in mod classes hits the
 * empty default; 26.x reads the vanilla part itself via {@code ValueInput}.
 *
 * <p>The methods are {@code public} here (interface); rule {@code mc26_entity_savedata_public} turns the
 * {@code protected} overrides in mod code into {@code public} for this purpose.
 */
public interface LegacyEntitySaveData {

	default void readAdditionalSaveData(CompoundTag tag) {
	}

	default void addAdditionalSaveData(CompoundTag tag) {
	}
}

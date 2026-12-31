package com.hbm_m.platform.legacy;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * [26.x] Old block entity save hooks using {@link CompoundTag} (1.21.1). From 1.21.6 onward, they go through
 * {@code ValueInput}/{@code ValueOutput}.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on
 * {@code BlockEntity}; at runtime, {@link com.hbm_m.platform.legacy.mixin.BlockEntityLegacySaveDataMixin} calls it at the end
 * of {@code saveAdditional/loadAdditional(ValueOutput/ValueInput)} with the complete BE tag (format as in 1.21.1).
 * Rule {@code mc26_be_savedata_public} makes the {@code protected} overrides in mod code {@code public}.
 */
public interface LegacyBlockEntitySaveData {

	default void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
	}

	default void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
	}

	/** {@code loadWithComponents(tag, registries)} aus 1.21.1 (26.x: {@code loadWithComponents(ValueInput)}). */
	default void loadWithComponents(CompoundTag tag, HolderLookup.Provider registries) {
		((net.minecraft.world.level.block.entity.BlockEntity) (Object) this).loadWithComponents(
				net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, registries, tag));
	}
}

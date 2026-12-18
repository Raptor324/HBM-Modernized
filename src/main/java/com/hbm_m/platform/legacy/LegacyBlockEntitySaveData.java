package com.hbm_m.platform.legacy;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * [26.x] Alte Block-Entity-Speicher-Hooks mit {@link CompoundTag} (1.21.1). Ab 1.21.6 laufen sie über
 * {@code ValueInput}/{@code ValueOutput}.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf
 * {@code BlockEntity}; zur Laufzeit ruft {@link com.hbm_m.platform.legacy.mixin.BlockEntityLegacySaveDataMixin} es am Ende
 * von {@code saveAdditional/loadAdditional(ValueOutput/ValueInput)} mit dem kompletten BE-Tag auf (Format wie 1.21.1).
 * Die Regel {@code mc26_be_savedata_public} macht die {@code protected}-Overrides im Mod-Code {@code public}.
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

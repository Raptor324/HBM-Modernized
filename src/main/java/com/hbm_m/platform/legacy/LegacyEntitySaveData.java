package com.hbm_m.platform.legacy;

import net.minecraft.nbt.CompoundTag;

/**
 * [26.x] Alte Entity-Speicher-Hooks mit {@link CompoundTag} (1.21.1). Ab 1.21.6 laufen sie über
 * {@code ValueInput}/{@code ValueOutput}.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf
 * {@code Entity}; zur Laufzeit hängt es {@link com.hbm_m.platform.legacy.mixin.EntityLegacySaveDataMixin} an und ruft es
 * am Ende von {@code Entity#load}/{@code Entity#saveWithoutId} mit dem kompletten Entity-Tag auf (gleiches Format
 * wie 1.21.1, alte Welten bleiben lesbar). {@code super.readAdditionalSaveData(tag)} in Mod-Klassen landet beim
 * leeren Default; den Vanilla-Teil liest 26.x selbst über {@code ValueInput}.
 *
 * <p>Die Methoden sind hier {@code public} (Interface); die Regel {@code mc26_entity_savedata_public} macht die
 * {@code protected}-Overrides im Mod-Code dafür {@code public}.
 */
public interface LegacyEntitySaveData {

	default void readAdditionalSaveData(CompoundTag tag) {
	}

	default void addAdditionalSaveData(CompoundTag tag) {
	}
}

package com.hbm_m.platform.legacy;

import java.util.function.BiFunction;
import java.util.function.Supplier;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

/**
 * [26.x] {@code SavedData} im Stil von 1.21.1: {@code save(CompoundTag, Provider)} + {@code SavedData.Factory}. In 26.x
 * werden gespeicherte Daten über einen {@code Codec} in einem {@link SavedDataType} beschrieben; der Codec hier liest und
 * schreibt über die alten Methoden ({@code CompoundTag}). Dateiname wie früher: {@code data/<name>.dat}.
 * Regel {@code mc26_saved_data}.
 */
// Leerzeichen im Supertyp: der voll qualifizierte Vanilla-Name würde sonst von mc26_saved_data getroffen.
public abstract class SavedData extends net.minecraft.world.level.saveddata. SavedData {

	public abstract CompoundTag save(CompoundTag tag, HolderLookup.Provider provider);

	/** {@code SavedData.Factory} aus 1.21.1. */
	public record Factory<T extends SavedData>(Supplier<T> constructor, BiFunction<CompoundTag, HolderLookup.Provider, T> deserializer,
			DataFixTypes type) {
	}

	/** {@code SavedDataStorage#computeIfAbsent(Factory, name)} aus 1.21.1. */
	public static <T extends SavedData> T computeIfAbsent(SavedDataStorage storage, Factory<T> factory, String name) {
		SavedDataType<T> type = new SavedDataType<>(Identifier.withDefaultNamespace(name), factory.constructor(),
				CompoundTag.CODEC.xmap(tag -> factory.deserializer().apply(tag, com.hbm_m.platform.PlatformHooks.bestEffortProvider()),
						data -> data.save(new CompoundTag(), com.hbm_m.platform.PlatformHooks.bestEffortProvider())),
				factory.type());
		return storage.computeIfAbsent(type);
	}
}

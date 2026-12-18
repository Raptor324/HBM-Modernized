package com.hbm_m.platform.legacy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * [26.x] Basisklasse für Mod-Entities, die in 1.21.1 direkt von {@link Entity} erben (Regel {@code mc26_legacy_entity}).
 *
 * <p>Implementiert die in 26.x neuen abstrakten Methoden. Die Speicherdaten laufen weiter über die alten
 * {@code CompoundTag}-Overrides ({@link LegacyEntitySaveData}); hier bleibt der {@code ValueInput}-Teil leer.
 */
// Mit Leerzeichen im Namen: "extends Entity {" / "extends net.minecraft.world.entity.Entity {" würden sonst
// von den Regeln mc26_legacy_entity(_fq) getroffen.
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

	/** Wie {@code Entity#hurt} in 1.21.1 ohne Override: kein Schaden. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}
}

package com.hbm_m.platform.legacy;

import java.util.function.Supplier;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.TypedEntityData;

/**
 * [26.x] Ersatz für Architecturys {@code ArchitecturySpawnEggItem} (in Architectury 22 entfernt).
 *
 * <p>Der Entity-Typ wird wie bei Vanilla über die Komponente {@code ENTITY_DATA} gesetzt, aber verzögert
 * ({@code delayedComponent}), weil die Mod-Entities beim Registrieren der Items noch nicht existieren.
 * Die Farben entfallen: Spawn-Eier haben in 26.x eigene Texturen (Item-Model), keine Tönung mehr.
 */
public class ArchitecturySpawnEggItem extends SpawnEggItem {

	public ArchitecturySpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int backgroundColor,
			int highlightColor, Item.Properties properties) {
		super(properties.delayedComponent(DataComponents.ENTITY_DATA,
				registries -> TypedEntityData.of(type.get(), new CompoundTag())));
	}
}

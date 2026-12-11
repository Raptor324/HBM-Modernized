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
 * Die Farben tönt das Ersatzmodell {@code item/template_spawn_egg} (siehe {@code LegacyItemRenderers}).
 */
public class ArchitecturySpawnEggItem extends SpawnEggItem {

	private final int backgroundColor;
	private final int highlightColor;

	public ArchitecturySpawnEggItem(Supplier<? extends EntityType<? extends Mob>> type, int backgroundColor,
			int highlightColor, Item.Properties properties) {
		super(properties.delayedComponent(DataComponents.ENTITY_DATA,
				registries -> TypedEntityData.of(type.get(), new CompoundTag())));
		this.backgroundColor = backgroundColor;
		this.highlightColor = highlightColor;
	}

	public int getColor(int tintIndex) {
		return 0xFF000000 | (tintIndex == 0 ? backgroundColor : highlightColor);
	}
}

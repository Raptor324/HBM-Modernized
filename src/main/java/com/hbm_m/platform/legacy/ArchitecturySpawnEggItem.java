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
 * [26.x] Replacement for Architectury's {@code ArchitecturySpawnEggItem} (removed in Architectury 22).
 *
 * <p>As in vanilla, the entity type is set via the {@code ENTITY_DATA} component, but deferred
 * ({@code delayedComponent}) because mod entities do not exist yet when items are registered.
 * The colors are tinted by the replacement model {@code item/template_spawn_egg} (see {@code LegacyItemRenderers}).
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

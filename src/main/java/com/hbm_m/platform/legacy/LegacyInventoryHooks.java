package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Ersatz für das Feld {@code Inventory.armor} aus 1.21.1: In 26.x liegt die Rüstung in {@code EntityEquipment}.
 * Liefert eine Momentaufnahme in der alten Reihenfolge (0 = Füße … 3 = Kopf); Schreibzugriffe gibt es im Quelltext
 * nicht. Interface-Injection auf {@code Inventory} + {@code InventoryLegacyHooksMixin}, Regel {@code mc26_inventory_armor}.
 */
public interface LegacyInventoryHooks {

	default List<ItemStack> hbm_mArmor() {
		Player player = ((Inventory) (Object) this).player;
		return List.of(player.getItemBySlot(EquipmentSlot.FEET), player.getItemBySlot(EquipmentSlot.LEGS),
				player.getItemBySlot(EquipmentSlot.CHEST), player.getItemBySlot(EquipmentSlot.HEAD));
	}
}

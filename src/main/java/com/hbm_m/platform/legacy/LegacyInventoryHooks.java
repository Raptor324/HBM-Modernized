package com.hbm_m.platform.legacy;

import java.util.List;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Replacement for the {@code Inventory.armor} field from 1.21.1: in 26.x, armor lives in {@code EntityEquipment}.
 * Returns a snapshot in the legacy order (0 = feet … 3 = head); there are no write accesses in the
 * source code. Interface injection on {@code Inventory} + {@code InventoryLegacyHooksMixin}, rule {@code mc26_inventory_armor}.
 */
public interface LegacyInventoryHooks {

	default List<ItemStack> hbm_mArmor() {
		Player player = ((Inventory) (Object) this).player;
		return List.of(player.getItemBySlot(EquipmentSlot.FEET), player.getItemBySlot(EquipmentSlot.LEGS),
				player.getItemBySlot(EquipmentSlot.CHEST), player.getItemBySlot(EquipmentSlot.HEAD));
	}
}

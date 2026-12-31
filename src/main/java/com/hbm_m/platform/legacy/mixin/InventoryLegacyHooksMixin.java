package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyInventoryHooks;

import net.minecraft.world.entity.player.Inventory;

/** [26.x] Attaches {@link LegacyInventoryHooks} to {@code Inventory} (counterpart to interface injection). */
@Mixin(Inventory.class)
public abstract class InventoryLegacyHooksMixin implements LegacyInventoryHooks {
}

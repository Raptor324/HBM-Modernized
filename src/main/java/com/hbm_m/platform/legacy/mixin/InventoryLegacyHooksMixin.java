package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyInventoryHooks;

import net.minecraft.world.entity.player.Inventory;

/** [26.x] Hängt {@link LegacyInventoryHooks} an {@code Inventory} (Gegenstück zur Interface-Injection). */
@Mixin(Inventory.class)
public abstract class InventoryLegacyHooksMixin implements LegacyInventoryHooks {
}

package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyItemStackHooks;

import net.minecraft.world.item.ItemStack;

/** [26.x] Hängt {@link LegacyItemStackHooks} an {@code ItemStack} (Gegenstück zur Interface-Injection). */
@Mixin(ItemStack.class)
public abstract class ItemStackLegacyHooksMixin implements LegacyItemStackHooks {
}

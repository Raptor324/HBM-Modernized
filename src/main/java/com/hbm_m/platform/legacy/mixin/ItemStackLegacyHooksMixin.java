package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyItemStackHooks;

import net.minecraft.world.item.ItemStack;

/** [26.x] Attaches {@link LegacyItemStackHooks} to {@code ItemStack} (counterpart to interface injection). */
@Mixin(ItemStack.class)
public abstract class ItemStackLegacyHooksMixin implements LegacyItemStackHooks {
}

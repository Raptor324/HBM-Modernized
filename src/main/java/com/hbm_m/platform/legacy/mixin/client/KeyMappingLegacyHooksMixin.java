package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.LegacyKeyMappingHooks;

import net.minecraft.client.KeyMapping;

/** [26.x] Attaches {@link LegacyKeyMappingHooks} to {@code KeyMapping} (counterpart to interface injection). */
@Mixin(KeyMapping.class)
public abstract class KeyMappingLegacyHooksMixin implements LegacyKeyMappingHooks {
}

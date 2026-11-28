package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.LegacyKeyMappingHooks;

import net.minecraft.client.KeyMapping;

/** [26.x] Hängt {@link LegacyKeyMappingHooks} an {@code KeyMapping} (Gegenstück zur Interface-Injection). */
@Mixin(KeyMapping.class)
public abstract class KeyMappingLegacyHooksMixin implements LegacyKeyMappingHooks {
}

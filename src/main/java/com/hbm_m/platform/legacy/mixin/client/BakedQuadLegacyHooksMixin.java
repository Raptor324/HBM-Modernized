package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.model.LegacyBakedQuadHooks;

import net.minecraft.client.resources.model.geometry.BakedQuad;

/** [26.x] Hängt {@link LegacyBakedQuadHooks} an {@code BakedQuad} (Gegenstück zur Interface-Injection). */
@Mixin(BakedQuad.class)
public abstract class BakedQuadLegacyHooksMixin implements LegacyBakedQuadHooks {
}

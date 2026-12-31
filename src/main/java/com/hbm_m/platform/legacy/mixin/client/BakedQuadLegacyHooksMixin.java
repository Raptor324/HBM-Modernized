package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.model.LegacyBakedQuadHooks;

import net.minecraft.client.renderer.block.model.BakedQuad;

/** [26.x] Attaches {@link LegacyBakedQuadHooks} to {@code BakedQuad} (counterpart to interface injection). */
@Mixin(BakedQuad.class)
public abstract class BakedQuadLegacyHooksMixin implements LegacyBakedQuadHooks {
}

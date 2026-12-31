package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.render.LegacyRenderTargetHooks;

/** [26.x] Attaches {@link LegacyRenderTargetHooks} to {@code RenderTarget} (counterpart to interface injection). */
@Mixin(com.mojang.blaze3d.pipeline.RenderTarget.class)
public abstract class RenderTargetLegacyHooksMixin implements LegacyRenderTargetHooks {
}

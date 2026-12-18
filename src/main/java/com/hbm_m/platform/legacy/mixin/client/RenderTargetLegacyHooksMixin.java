package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.render.LegacyRenderTargetHooks;

/** [26.x] Hängt {@link LegacyRenderTargetHooks} an {@code RenderTarget} (Gegenstück zur Interface-Injection). */
@Mixin(com.mojang.blaze3d.pipeline.RenderTarget.class)
public abstract class RenderTargetLegacyHooksMixin implements LegacyRenderTargetHooks {
}

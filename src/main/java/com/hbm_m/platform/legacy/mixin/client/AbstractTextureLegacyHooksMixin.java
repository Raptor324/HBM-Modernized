package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.render.LegacyGlTextureHooks;

/** [26.x] Attaches {@link LegacyGlTextureHooks} to {@code AbstractTexture} (counterpart to interface injection). */
@Mixin(net.minecraft.client.renderer.texture.AbstractTexture.class)
public abstract class AbstractTextureLegacyHooksMixin implements LegacyGlTextureHooks {
}

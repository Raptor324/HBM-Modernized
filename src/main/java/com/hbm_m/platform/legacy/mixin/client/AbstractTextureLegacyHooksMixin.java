package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.render.LegacyGlTextureHooks;

/** [26.x] Hängt {@link LegacyGlTextureHooks} an {@code AbstractTexture} (Gegenstück zur Interface-Injection). */
@Mixin(net.minecraft.client.renderer.texture.AbstractTexture.class)
public abstract class AbstractTextureLegacyHooksMixin implements LegacyGlTextureHooks {
}

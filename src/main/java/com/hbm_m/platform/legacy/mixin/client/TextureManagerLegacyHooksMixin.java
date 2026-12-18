package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.client.render.LegacyTextureManagerHooks;

/** [26.x] Hängt {@link LegacyTextureManagerHooks} an {@code TextureManager} (Gegenstück zur Interface-Injection). */
@Mixin(net.minecraft.client.renderer.texture.TextureManager.class)
public abstract class TextureManagerLegacyHooksMixin implements LegacyTextureManagerHooks {
}

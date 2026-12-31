package com.hbm_m.platform.legacy.client.render;

import com.hbm_m.platform.legacy.client.LegacyRenderSystem;

import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] {@code TextureManager#bindForSetup(id)} from 1.21.1: binds the texture for raw GL code (OpenGL backend only).
 * Interface injection onto {@code TextureManager} + {@code client.TextureManagerLegacyHooksMixin}.
 */
public interface LegacyTextureManagerHooks {

	default void bindForSetup(ResourceLocation location) {
		if (!LegacyRenderSystem.isOpenGl()) return;
		int id = LegacyGlTextureHooks.glId(((TextureManager) (Object) this).getTexture(location).getTexture());
		com.mojang.blaze3d.platform.GlStateManager._bindTexture(id);
	}
}

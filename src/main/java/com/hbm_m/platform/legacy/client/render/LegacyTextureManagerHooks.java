package com.hbm_m.platform.legacy.client.render;

import com.hbm_m.platform.legacy.client.LegacyRenderSystem;

import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/**
 * [26.x] {@code TextureManager#bindForSetup(id)} aus 1.21.1: bindet die Textur für rohen GL-Code (nur OpenGL-Backend).
 * Interface-Injection auf {@code TextureManager} + {@code client.TextureManagerLegacyHooksMixin}.
 */
public interface LegacyTextureManagerHooks {

	default void bindForSetup(Identifier location) {
		if (!LegacyRenderSystem.isOpenGl()) return;
		int id = LegacyGlTextureHooks.glId(((TextureManager) (Object) this).getTexture(location).getTexture());
		com.mojang.renderpearl.backend.opengl.GlStateManager._bindTexture(id);
	}
}

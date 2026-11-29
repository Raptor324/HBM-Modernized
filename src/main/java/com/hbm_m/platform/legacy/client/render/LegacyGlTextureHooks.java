package com.hbm_m.platform.legacy.client.render;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import net.minecraft.client.renderer.texture.AbstractTexture;

/**
 * [26.x] {@code AbstractTexture#getId()} aus 1.21.1 (GL-Texture-ID für rohen GL-Code wie Nucleus). In 26.x kapselt
 * renderpearl die Textur; mit OpenGL-Backend liefert {@link GlTexture#glId()} die ID, sonst 0.
 * Interface-Injection auf {@code AbstractTexture} + {@code client.AbstractTextureLegacyHooksMixin}.
 */
public interface LegacyGlTextureHooks {

	default int getId() {
		return glId(((AbstractTexture) (Object) this).getTexture());
	}

	static int glId(GpuTexture texture) {
		return texture instanceof GlTexture gl ? gl.glId() : 0;
	}
}

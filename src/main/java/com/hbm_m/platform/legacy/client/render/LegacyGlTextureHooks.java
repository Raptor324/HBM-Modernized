package com.hbm_m.platform.legacy.client.render;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;

import net.minecraft.client.renderer.texture.AbstractTexture;

/**
 * [26.x] {@code AbstractTexture#getId()} from 1.21.1 (GL texture ID for raw GL code such as Nucleus). In 26.x,
 * renderpearl wraps the texture; with the OpenGL backend {@link GlTexture#glId()} returns the ID, otherwise 0.
 * Interface injection on {@code AbstractTexture} + {@code client.AbstractTextureLegacyHooksMixin}.
 */
public interface LegacyGlTextureHooks {

	default int getId() {
		return glId(((AbstractTexture) (Object) this).getTexture());
	}

	static int glId(GpuTexture texture) {
		return texture instanceof GlTexture gl ? gl.glId() : 0;
	}
}

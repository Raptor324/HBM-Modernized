package com.hbm_m.platform.legacy.client.particle;

import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * [26.x] Ersatz für das alte {@code net.minecraft.client.particle.ParticleRenderType}-Interface (1.21.1).
 *
 * <p>In 26.x ist {@code ParticleRenderType} ein Record, der nur eine Partikel-Gruppe benennt, und die
 * {@code begin()}-Hooks gibt es nicht mehr. Stonecutter biegt den Import auf diese Klasse um
 * (Regel {@code mc26_particles}); eigene Render-Typen bestimmen über {@link #legacyRenderType()},
 * mit welchem {@link RenderType} {@link LegacyParticleGroup} ihre Vertices abgibt.
 */
public interface ParticleRenderType {

	ParticleRenderType PARTICLE_SHEET_OPAQUE = new ParticleRenderType() {
		@Override
		public RenderType legacyRenderType() {
			return LegacyParticleRenderTypes.opaque();
		}
	};
	ParticleRenderType PARTICLE_SHEET_TRANSLUCENT = new ParticleRenderType() {};
	ParticleRenderType PARTICLE_SHEET_LIT = new ParticleRenderType() {};

	default RenderType legacyRenderType() {
		return LegacyParticleRenderTypes.translucent();
	}
}

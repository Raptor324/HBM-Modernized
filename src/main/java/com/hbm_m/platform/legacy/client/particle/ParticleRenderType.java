package com.hbm_m.platform.legacy.client.particle;

import net.minecraft.client.renderer.RenderType;

/**
 * [26.x] Replacement for the legacy {@code net.minecraft.client.particle.ParticleRenderType} interface (1.21.1).
 *
 * <p>In 26.x {@code ParticleRenderType} is a record that only names a particle group, and the
 * {@code begin()} hooks no longer exist. Stonecutter redirects the import to this class
 * (rule {@code mc26_particles}); custom render types specify via {@link #legacyRenderType()}
 * which {@link RenderType} {@link LegacyParticleGroup} uses to submit their vertices.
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

package com.hbm_m.platform.legacy.client.particle;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;

/**
 * [26.x] {@code Particle#setColor} only exists on {@link SingleQuadParticle} in 26.x.
 *
 * <p>Stonecutter rewrites {@code fx.setColor(r, g, b)} on particles returned by {@code ParticleEngine#createParticle}
 * to {@code ParticleCompat.setColor(fx, r, g, b)} (rule {@code mc26_particle_setcolor}).
 */
public final class ParticleCompat {

	private ParticleCompat() {}

	/** NT particles (custom engine) have their own setColor; the rule also matches them by variable name. */
	public static void setColor(com.hbm_m.particle.nt.ParticleDropNT particle, float r, float g, float b) {
		particle.setColor(r, g, b);
	}

	public static void setColor(Particle particle, float r, float g, float b) {
		if (particle instanceof SingleQuadParticle quad) {
			quad.setColor(r, g, b);
		} else if (particle instanceof TextureSheetParticle legacy) {
			legacy.setColor(r, g, b);
		}
	}
}

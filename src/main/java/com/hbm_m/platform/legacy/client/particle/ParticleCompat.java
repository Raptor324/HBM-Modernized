package com.hbm_m.platform.legacy.client.particle;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;

/**
 * [26.x] {@code Particle#setColor} gibt es in 26.x nur noch auf {@link SingleQuadParticle}.
 *
 * <p>Stonecutter schreibt {@code fx.setColor(r, g, b)} auf von {@code ParticleEngine#createParticle} gelieferte
 * Partikel zu {@code ParticleCompat.setColor(fx, r, g, b)} um (Regel {@code mc26_particle_setcolor}).
 */
public final class ParticleCompat {

	private ParticleCompat() {}

	/** NT-Partikel (eigene Engine) haben ihr eigenes setColor; die Regel trifft sie über den Variablennamen mit. */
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

package com.hbm_m.platform.legacy.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;

/**
 * [26.x] {@code ParticleProvider} mit der alten {@code createParticle}-Signatur (1.21.1, ohne {@link RandomSource}).
 *
 * <p>Stonecutter biegt den Import auf diese Klasse um (Regel {@code mc26_particles}). Sie erweitert das
 * 26.x-Interface, damit Provider weiterhin bei {@code RegisterParticleProvidersEvent} angemeldet werden können.
 */
@FunctionalInterface
public interface ParticleProvider<T extends ParticleOptions> extends net.minecraft.client.particle.ParticleProvider<T> {

	Particle createParticle(T options, ClientLevel level, double x, double y, double z,
			double xSpeed, double ySpeed, double zSpeed);

	@Override
	default Particle createParticle(T options, ClientLevel level, double x, double y, double z,
			double xSpeed, double ySpeed, double zSpeed, RandomSource random) {
		return createParticle(options, level, x, y, z, xSpeed, ySpeed, zSpeed);
	}
}

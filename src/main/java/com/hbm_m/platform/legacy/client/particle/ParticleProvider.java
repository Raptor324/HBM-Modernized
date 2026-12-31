package com.hbm_m.platform.legacy.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;

/**
 * [26.x] {@code ParticleProvider} with the legacy {@code createParticle} signature (1.21.1, without {@link RandomSource}).
 *
 * <p>Stonecutter redirects the import to this class (rule {@code mc26_particles}). It extends the
 * 26.x interface so providers can still be registered with {@code RegisterParticleProvidersEvent}.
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

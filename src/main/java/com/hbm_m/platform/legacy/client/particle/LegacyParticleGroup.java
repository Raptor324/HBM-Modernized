package com.hbm_m.platform.legacy.client.particle;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleGroupsEvent;

/**
 * [26.x] Partikel-Gruppe für {@link TextureSheetParticle} (alter Immediate-Mode-Stil).
 *
 * <p>Beim Extract ruft sie für jede sichtbare Partikel das alte {@code render(VertexConsumer, Camera, pt)}
 * auf und zeichnet die (kamerarelativen) Vertices pro {@link ParticleRenderType#legacyRenderType()} in einen
 * {@link RecordingBufferSource} auf. Beim Submit gehen sie als Custom-Geometry mit Identitäts-Pose raus.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public class LegacyParticleGroup extends ParticleGroup<TextureSheetParticle> {

	public static final net.minecraft.client.particle.ParticleRenderType RENDER_TYPE =
			new net.minecraft.client.particle.ParticleRenderType(RefStrings.MODID + ":legacy", "hbm");

	private static boolean loggedFailure;

	public LegacyParticleGroup(ParticleEngine engine) {
		super(engine);
	}

	@SubscribeEvent
	public static void register(RegisterParticleGroupsEvent event) {
		event.register(RENDER_TYPE, LegacyParticleGroup::new);
	}

	@Override
	public ParticleGroupRenderState extractRenderState(Frustum frustum, Camera camera, float partialTick) {
		State state = spare != null ? spare : new State();
		spare = null;
		for (TextureSheetParticle particle : this.particles) {
			if (frustum != null && !frustum.isVisible(particle.getRenderBoundingBox(partialTick))) {
				continue;
			}
			try {
				particle.render(state.buffers.getBuffer(particle.getRenderType().legacyRenderType()), camera, partialTick);
			} catch (RuntimeException e) {
				// Eine kaputte Partikel soll nicht den ganzen Frame mitnehmen.
				if (!loggedFailure) {
					loggedFailure = true;
					MainRegistry.LOGGER.error("Legacy particle {} failed to render", particle, e);
				}
				particle.remove();
			}
		}
		return state;
	}

	/** Vom letzten Bild zurückgegeben; seine Arrays haben schon die richtige Grösse. */
	private State spare;

	private final class State implements ParticleGroupRenderState {
		private final RecordingBufferSource buffers = new RecordingBufferSource();

		@Override
		public void submit(SubmitNodeCollector collector, CameraRenderState cameraState) {
			buffers.submitTo(collector);
		}

		@Override
		public void clear() {
			buffers.reset();
			spare = this;
		}
	}
}

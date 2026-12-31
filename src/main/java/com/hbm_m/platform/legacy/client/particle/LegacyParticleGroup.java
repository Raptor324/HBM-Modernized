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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleGroupsEvent;

/**
 * [26.x] Particle group for {@link TextureSheetParticle} (legacy immediate-mode style).
 *
 * <p>During extract, it calls the legacy {@code render(VertexConsumer, Camera, pt)} for each visible
 * particle and records the (camera-relative) vertices per {@link ParticleRenderType#legacyRenderType()} into a
 * {@link RecordingBufferSource}. During submit, they are emitted as custom geometry with an identity pose.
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
		State state = new State();
		for (TextureSheetParticle particle : this.particles) {
			if (frustum != null && !frustum.isVisible(particle.getRenderBoundingBox(partialTick))) {
				continue;
			}
			try {
				particle.render(state.buffers.getBuffer(particle.getRenderType().legacyRenderType()), camera, partialTick);
			} catch (RuntimeException e) {
				// A broken particle should not take down the entire frame.
				if (!loggedFailure) {
					loggedFailure = true;
					MainRegistry.LOGGER.error("Legacy particle {} failed to render", particle, e);
				}
				particle.remove();
			}
		}
		return state;
	}

	private static final class State implements ParticleGroupRenderState {
		private final RecordingBufferSource buffers = new RecordingBufferSource();

		@Override
		public void submit(SubmitNodeCollector collector, CameraRenderState cameraState) {
			buffers.flushTo(collector);
		}

		@Override
		public void clear() {
			buffers.clear();
		}
	}
}

package com.hbm_m.platform.legacy.client.particle;

import com.hbm_m.lib.RefStrings;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/**
 * [26.x] RenderTypes for legacy-style particles ({@link TextureSheetParticle#render}).
 *
 * <p>All draw onto the particle atlas in vanilla particle format (position, UV, color, light).
 * Normal, fullbright, and long-range particles share the vanilla {@code TRANSLUCENT_PARTICLE} pipeline;
 * fullbright is still achieved via {@code getLightColor() == FULL_BRIGHT}. Additive particles
 * (RBMK flames, black-backed sheets) get their own pipeline with
 * {@code glBlendFunc(SRC_ALPHA, ONE)} as in the 1.7.10 original.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyParticleRenderTypes {

	public static final RenderPipeline ADDITIVE_PARTICLE_PIPELINE = RenderPipeline.builder(RenderPipelines.PARTICLE_SNIPPET)
			.withLocation(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "pipeline/additive_particle"))
			.withColorTargetState(new ColorTargetState(
					new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO)))
			.build();

	private static RenderType opaque;
	private static RenderType translucent;
	private static RenderType additive;

	private LegacyParticleRenderTypes() {}

	@SubscribeEvent
	public static void registerPipelines(RegisterRenderPipelinesEvent event) {
		event.registerPipeline(ADDITIVE_PARTICLE_PIPELINE);
	}

	public static RenderType opaque() {
		if (opaque == null) {
			opaque = create("hbm_m_legacy_particle_opaque", RenderPipelines.OPAQUE_PARTICLE);
		}
		return opaque;
	}

	public static RenderType translucent() {
		if (translucent == null) {
			translucent = create("hbm_m_legacy_particle_translucent", RenderPipelines.TRANSLUCENT_PARTICLE);
		}
		return translucent;
	}

	public static RenderType additive() {
		if (additive == null) {
			additive = create("hbm_m_legacy_particle_additive", ADDITIVE_PARTICLE_PIPELINE);
		}
		return additive;
	}

	private static RenderType create(String name, RenderPipeline pipeline) {
		return RenderType.create(name, RenderSetup.builder(pipeline)
				.withTexture("Sampler0", TextureAtlas.LOCATION_PARTICLES)
				.useLightmap()
				.createRenderSetup());
	}
}

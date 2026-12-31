package com.hbm_m.platform.legacy.client.render;

import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/**
 * [26.x] Celestial objects from {@code RenderNTMSkybox} (Lode Star, Digamma Star, Satellite). The legacy path via
 * Tesselator and {@code BufferUploader} draws nothing on 26.x; here, after the vanilla sky
 * ({@code AfterSky}), a dedicated RenderPass targets the main render target, like {@code SkyRenderer#drawCelestialBody}.
 *
 * <p>Pipeline like {@code RenderPipelines.CELESTIAL}, but additive ({@code SRC_ALPHA, ONE}) as in the original;
 * the color passes through the ColorModulator of DynamicTransforms.
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class SkyQuads26 {

	public static final RenderPipeline ADDITIVE_CELESTIAL = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withLocation(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "pipeline/additive_celestial"))
			.withVertexShader("core/position_tex")
			.withFragmentShader("core/position_tex")
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.SAMPLER0)
			.withColorTargetState(new ColorTargetState(
					new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO)))
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.build();

	private static GpuBuffer quad;
	private static RenderSystem.AutoStorageIndexBuffer indices;

	private SkyQuads26() {}

	@SubscribeEvent
	public static void registerPipelines(RegisterRenderPipelinesEvent event) {
		event.registerPipeline(ADDITIVE_CELESTIAL);
	}

	/**
	 * Draws the original quad {@code (-s, d, -s) … (-s, d, s)} with UV as in {@code RenderNTMSkybox.quad}.
	 *
	 * @param pose sky basis (inverse camera rotation) including local rotations
	 */
	public static void draw(ResourceLocation texture, Matrix4f pose, float s, float d, float r, float g, float b, float a) {
		RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
		if (target.getColorTextureView() == null) return;
		AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
		if (quad == null) {
			quad = buildQuad();
			indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		}
		Matrix4f model = new Matrix4f(pose).scale(s, d, s);
		GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(model, new Vector4f(r, g, b, a));
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HBM sky object",
				target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(ADDITIVE_CELESTIAL));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transforms);
			pass.setUniform("Sampler0", tex.getTextureView(), tex.getSampler());
			pass.setVertexBuffer(0, quad.slice());
			pass.setIndexBuffer(indices.getBuffer(6), indices.type());
			pass.drawIndexed(6, 1, 0, 0, 0);
		}
	}

	private static GpuBuffer buildQuad() {
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(4 * DefaultVertexFormat.POSITION_TEX.getVertexSize())) {
			BufferBuilder builder = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
			builder.addVertex(-1.0F, 1.0F, -1.0F).setUv(0.0F, 0.0F);
			builder.addVertex(1.0F, 1.0F, -1.0F).setUv(0.0F, 1.0F);
			builder.addVertex(1.0F, 1.0F, 1.0F).setUv(1.0F, 1.0F);
			builder.addVertex(-1.0F, 1.0F, 1.0F).setUv(1.0F, 0.0F);
			try (MeshData mesh = builder.buildOrThrow()) {
				return RenderSystem.getDevice().createBuffer(() -> "HBM sky quad", 32, mesh.vertexBuffer());
			}
		}
	}
}

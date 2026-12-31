package com.hbm_m.platform.legacy.client;

import java.util.function.Function;

import com.mojang.blaze3d.platform.Lighting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/**
 * [26.x] Client helpers for 1.21.1 APIs that no longer exist in that form:
 * {@code Minecraft#getTextureAtlas(location)} and the static {@code Lighting.setupFor*Items()} methods.
 * Rules {@code mc26_texture_atlas}, {@code mc26_lighting}.
 */
public final class LegacyClient {

	private LegacyClient() {}

	/** Looks up an atlas by its texture location (e.g. {@code textures/atlas/blocks.png}), as in 1.21.1. */
	public static Function<ResourceLocation, TextureAtlasSprite> getTextureAtlas(ResourceLocation textureLocation) {
		TextureAtlas[] found = new TextureAtlas[1];
		Minecraft.getInstance().getAtlasManager().forEach((id, atlas) -> {
			if (found[0] == null && (atlas.location().equals(textureLocation) || id.equals(textureLocation))) {
				found[0] = atlas;
			}
		});
		if (found[0] == null) {
			throw new IllegalArgumentException("Unbekannter Atlas: " + textureLocation);
		}
		TextureAtlas atlas = found[0];
		return atlas::getSprite;
	}

	public static void setupFor3DItems() {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);
	}

	public static void setupForFlatItems() {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_FLAT);
	}

	public static void setupForEntityInInventory() {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
	}

	public static void setupLevel() {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
	}

	private static final MultiBufferSource.BufferSource BUFFER_SOURCE = new MultiBufferSource.BufferSource();

	/**
	 * {@code Minecraft#renderBuffers().bufferSource()} from 1.21.1: a recording buffer whose {@code endBatch()}
	 * submits to the active legacy renderer's collector. Rule {@code mc26_render_buffers}.
	 */
	public static MultiBufferSource.BufferSource bufferSource(Minecraft minecraft) {
		return BUFFER_SOURCE;
	}

	/**
	 * {@code gameRenderer.lightTexture().turnOnLightLayer()}: RenderPipelines bind the lightmap themselves in 26.x,
	 * but raw GL code (Nucleus) still needs it as shader texture 2 and on the active unit.
	 */
	public static void turnOnLightLayer(Minecraft minecraft) {
		if (!LegacyRenderSystem.isOpenGl()) return;
		int id = com.hbm_m.platform.legacy.client.render.LegacyGlTextureHooks
				.glId(minecraft.gameRenderer.levelLightmap().texture());
		if (id > 0) {
			LegacyRenderSystem.setShaderTexture(2, id);
			LegacyRenderSystem.bindTexture(id);
		}
	}

	/** {@code gameRenderer.lightTexture().turnOffLightLayer()}: siehe {@link #turnOnLightLayer}. */
	public static void turnOffLightLayer(Minecraft minecraft) {}

	/**
	 * {@code guiGraphics.bufferSource()} aus 1.21.1. Siehe {@link GuiGeometry}.
	 */
	public static MultiBufferSource.BufferSource guiBufferSource(net.minecraft.client.gui.GuiGraphics guiGraphics) {
		return GuiGeometry.source(guiGraphics);
	}

	/** {@code consumer.putBulkData(pose, quad, r, g, b, a, light, overlay)} aus 1.21.1 → {@code putBakedQuad}. */
	public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.renderer.block.model.BakedQuad quad,
			float r, float g, float b, float a, int light, int overlay) {
		com.mojang.blaze3d.vertex.QuadInstance instance = new com.mojang.blaze3d.vertex.QuadInstance();
		instance.setColor(((int) (a * 255f) & 0xFF) << 24 | ((int) (r * 255f) & 0xFF) << 16
				| ((int) (g * 255f) & 0xFF) << 8 | ((int) (b * 255f) & 0xFF));
		instance.setLightCoords(light);
		instance.setOverlayCoords(overlay);
		consumer.putBakedQuad(pose, quad, instance);
	}

	/** 1.20.1 overload without alpha ({@code putBulkData(pose, quad, r, g, b, light, overlay)}). */
	public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.renderer.block.model.BakedQuad quad,
			float r, float g, float b, int light, int overlay) {
		putBulkData(consumer, pose, quad, r, g, b, 1.0F, light, overlay);
	}

	/** NeoForge 1.21.1 overload with {@code readExistingColor}/AO flag; the flag has no equivalent in 26.x. */
	public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.renderer.block.model.BakedQuad quad,
			float r, float g, float b, float a, int light, int overlay, boolean flag) {
		putBulkData(consumer, pose, quad, r, g, b, a, light, overlay);
	}

	/** {@code gameRenderer.overlayTexture().setupOverlayColor()}: the pipeline binds the overlay itself in 26.x. */
	public static void setupOverlayColor(Object minecraft) {}

	/** {@code gameRenderer.overlayTexture().teardownOverlayColor()}: siehe {@link #setupOverlayColor}. */
	public static void teardownOverlayColor(Object minecraft) {}

	/** Wireframe box matching {@code LevelRenderer#renderLineBox} (1.21.1; removed in 26.x), rule {@code mc26_line_box}. */
	public static void renderLineBox(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer,
			net.minecraft.world.phys.AABB box, float r, float g, float b, float a) {
		renderLineBox(poseStack, consumer, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, r, g, b, a);
	}

	public static void renderLineBox(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ, float r, float g, float b, float a) {
		com.mojang.blaze3d.vertex.PoseStack.Pose pose = poseStack.last();
		float x0 = (float) minX, y0 = (float) minY, z0 = (float) minZ;
		float x1 = (float) maxX, y1 = (float) maxY, z1 = (float) maxZ;
		// 12 edges, two vertices each with edge direction as normal (as in the original)
		edge(pose, consumer, x0, y0, z0, x1, y0, z0, r, g, b, a);
		edge(pose, consumer, x0, y0, z0, x0, y1, z0, r, g, b, a);
		edge(pose, consumer, x0, y0, z0, x0, y0, z1, r, g, b, a);
		edge(pose, consumer, x1, y0, z0, x1, y1, z0, r, g, b, a);
		edge(pose, consumer, x1, y1, z0, x0, y1, z0, r, g, b, a);
		edge(pose, consumer, x0, y1, z0, x0, y1, z1, r, g, b, a);
		edge(pose, consumer, x0, y1, z1, x0, y0, z1, r, g, b, a);
		edge(pose, consumer, x0, y0, z1, x1, y0, z1, r, g, b, a);
		edge(pose, consumer, x1, y0, z1, x1, y0, z0, r, g, b, a);
		edge(pose, consumer, x0, y1, z1, x1, y1, z1, r, g, b, a);
		edge(pose, consumer, x1, y0, z1, x1, y1, z1, r, g, b, a);
		edge(pose, consumer, x1, y1, z0, x1, y1, z1, r, g, b, a);
	}

	private static void edge(com.mojang.blaze3d.vertex.PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer consumer,
			float ax, float ay, float az, float bx, float by, float bz, float r, float g, float b, float a) {
		float nx = Math.signum(bx - ax), ny = Math.signum(by - ay), nz = Math.signum(bz - az);
		consumer.addVertex(pose, ax, ay, az).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(1.0F);
		consumer.addVertex(pose, bx, by, bz).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(1.0F);
	}

	private static final java.util.Map<String, Integer> DYNAMIC_COUNTERS = new java.util.HashMap<>();

	/**
	 * {@code TextureManager#register(String, DynamicTexture)} from 1.21.1 (removed in 26.x): assigns
	 * {@code minecraft:dynamic/<prefix>_<n>} like the original and registers the texture. Rule {@code mc26_texture_misc}.
	 */
	public static ResourceLocation registerDynamic(net.minecraft.client.renderer.texture.TextureManager manager, String prefix,
			net.minecraft.client.renderer.texture.DynamicTexture texture) {
		int n = DYNAMIC_COUNTERS.merge(prefix, 1, Integer::sum);
		ResourceLocation id = ResourceLocation.withDefaultNamespace(String.format(java.util.Locale.ROOT, "dynamic/%s_%d", prefix, n));
		manager.register(id, texture);
		return id;
	}

	/** {@code GameRenderer#lightTexture().updateLightTexture(pt)}: in 26.x the game maintains the lightmap itself (rule {@code mc26_game_renderer}). */
	public static void updateLightTexture(float partialTick) {
	}
}

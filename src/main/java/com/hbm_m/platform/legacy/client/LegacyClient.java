package com.hbm_m.platform.legacy.client;

import java.util.function.Function;

import com.mojang.blaze3d.platform.Lighting;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

/**
 * [26.x] Client-Hilfen mit der API aus 1.21.1, die es so nicht mehr gibt:
 * {@code Minecraft#getTextureAtlas(location)} und die statischen {@code Lighting.setupFor*Items()}.
 * Regeln {@code mc26_texture_atlas}, {@code mc26_lighting}.
 */
public final class LegacyClient {

	private LegacyClient() {}

	/** Atlas über seine Texturposition (z. B. {@code textures/atlas/blocks.png}), wie 1.21.1. */
	public static Function<Identifier, TextureAtlasSprite> getTextureAtlas(Identifier textureLocation) {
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
	 * {@code Minecraft#renderBuffers().bufferSource()} aus 1.21.1: ein aufzeichnender Puffer, dessen {@code endBatch()}
	 * an den Collector des laufenden Legacy-Renderers geht. Regel {@code mc26_render_buffers}.
	 */
	public static MultiBufferSource.BufferSource bufferSource(Minecraft minecraft) {
		return BUFFER_SOURCE;
	}

	/**
	 * {@code gameRenderer.lightTexture().turnOnLightLayer()}: RenderPipelines binden die Lightmap in 26.x selbst, der
	 * rohe GL-Code (Nucleus) braucht sie aber weiterhin als Shader-Textur 2 und auf der aktiven Einheit.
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
	 * {@code guiGraphics.bufferSource()} aus 1.21.1. Die GUI von 26.x sammelt Elemente statt sofort zu zeichnen; der
	 * aufzeichnende Puffer hat dort keinen Collector und verwirft die Geometrie. TODO(26.x): GUI-Elemente.
	 */
	public static MultiBufferSource.BufferSource guiBufferSource(Object guiGraphics) {
		return BUFFER_SOURCE;
	}

	/** {@code consumer.putBulkData(pose, quad, r, g, b, a, light, overlay)} aus 1.21.1 → {@code putBakedQuad}. */
	public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.resources.model.geometry.BakedQuad quad,
			float r, float g, float b, float a, int light, int overlay) {
		com.mojang.blaze3d.vertex.QuadInstance instance = new com.mojang.blaze3d.vertex.QuadInstance();
		instance.setColor(((int) (a * 255f) & 0xFF) << 24 | ((int) (r * 255f) & 0xFF) << 16
				| ((int) (g * 255f) & 0xFF) << 8 | ((int) (b * 255f) & 0xFF));
		instance.setLightCoords(light);
		instance.setOverlayCoords(overlay);
		consumer.putBakedQuad(pose, quad, instance);
	}

	/** 1.20.1-Form ohne Alpha ({@code putBulkData(pose, quad, r, g, b, light, overlay)}). */
	public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.resources.model.geometry.BakedQuad quad,
			float r, float g, float b, int light, int overlay) {
		putBulkData(consumer, pose, quad, r, g, b, 1.0F, light, overlay);
	}

	/** NeoForge-1.21.1-Form mit {@code readExistingColor}/AO-Flag; das Flag hat in 26.x keine Entsprechung. */
	public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			com.mojang.blaze3d.vertex.PoseStack.Pose pose, net.minecraft.client.resources.model.geometry.BakedQuad quad,
			float r, float g, float b, float a, int light, int overlay, boolean flag) {
		putBulkData(consumer, pose, quad, r, g, b, a, light, overlay);
	}

	/** {@code gameRenderer.overlayTexture().setupOverlayColor()}: das Overlay bindet in 26.x die Pipeline selbst. */
	public static void setupOverlayColor(Object minecraft) {}

	/** {@code gameRenderer.overlayTexture().teardownOverlayColor()}: siehe {@link #setupOverlayColor}. */
	public static void teardownOverlayColor(Object minecraft) {}

	/** Linienquader wie {@code LevelRenderer#renderLineBox} (1.21.1; in 26.x entfernt), Regel {@code mc26_line_box}. */
	public static void renderLineBox(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer,
			net.minecraft.world.phys.AABB box, float r, float g, float b, float a) {
		renderLineBox(poseStack, consumer, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, r, g, b, a);
	}

	public static void renderLineBox(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer consumer,
			double minX, double minY, double minZ, double maxX, double maxY, double maxZ, float r, float g, float b, float a) {
		com.mojang.blaze3d.vertex.PoseStack.Pose pose = poseStack.last();
		float x0 = (float) minX, y0 = (float) minY, z0 = (float) minZ;
		float x1 = (float) maxX, y1 = (float) maxY, z1 = (float) maxZ;
		// 12 Kanten, je zwei Eckpunkte mit Kantenrichtung als Normale (wie im Original)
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
	 * {@code TextureManager#register(String, DynamicTexture)} aus 1.21.1 (in 26.x entfernt): vergibt
	 * {@code minecraft:dynamic/<präfix>_<n>} wie das Original und meldet die Textur an. Regel {@code mc26_texture_misc}.
	 */
	public static Identifier registerDynamic(net.minecraft.client.renderer.texture.TextureManager manager, String prefix,
			net.minecraft.client.renderer.texture.DynamicTexture texture) {
		int n = DYNAMIC_COUNTERS.merge(prefix, 1, Integer::sum);
		Identifier id = Identifier.withDefaultNamespace(String.format(java.util.Locale.ROOT, "dynamic/%s_%d", prefix, n));
		manager.register(id, texture);
		return id;
	}

	/** {@code GameRenderer#lightTexture().updateLightTexture(pt)}: in 26.x pflegt das Spiel die Lightmap selbst (Regel {@code mc26_game_renderer}). */
	public static void updateLightTexture(float partialTick) {
	}
}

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

	/** {@code gameRenderer.lightTexture().turnOnLightLayer()}: in 26.x bindet die RenderPipeline die Lightmap selbst. */
	public static void turnOnLightLayer(Minecraft minecraft) {}

	/** {@code gameRenderer.lightTexture().turnOffLightLayer()}: siehe {@link #turnOnLightLayer}. */
	public static void turnOffLightLayer(Minecraft minecraft) {}
}

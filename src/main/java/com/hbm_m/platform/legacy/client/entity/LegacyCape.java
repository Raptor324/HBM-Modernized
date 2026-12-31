package com.hbm_m.platform.legacy.client.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;

/**
 * [26.x] Replacement for {@code PlayerModel#renderCloak} (removed; capes have their own
 * {@code PlayerCapeModel} in 26.x). Draws the cape part of the vanilla cape layer. Rule {@code mc26_living_layer}.
 */
public final class LegacyCape {

	private static ModelPart cape;

	private LegacyCape() {}

	public static void render(Object playerModel, PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
		ModelPart part = cape();
		if (part != null) {
			part.render(poseStack, consumer, light, overlay);
		}
	}

	private static ModelPart cape() {
		if (cape == null) {
			ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_CAPE);
			try {
				cape = root.getChild("body").getChild("cape");
			} catch (RuntimeException e) {
				cape = root;
			}
			cape.setPos(0.0F, 0.0F, 0.0F);
		}
		return cape;
	}

	/** Clear cache on resource reload. */
	public static void clear() {
		cape = null;
	}
}

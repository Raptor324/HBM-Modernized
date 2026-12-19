package com.hbm_m.platform.legacy.client.entity;

import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * [26.x] {@code RenderLayer<T, M>} aus 1.21.1 für die Mob-Renderer des Mods: {@code render(…, entity, limbSwing, …)}
 * wird von {@link LegacyMobRenderer} nach dem Modell aufgerufen. Regel {@code mc26_mob_renderer}.
 */
public abstract class LegacyRenderLayer<T extends Entity, M extends LegacyEntityModel<T>> {

	private final LegacyRenderLayerParent<T, M> renderer;

	protected LegacyRenderLayer(LegacyRenderLayerParent<T, M> renderer) {
		this.renderer = renderer;
	}

	public M getParentModel() {
		return renderer.getModel();
	}

	protected ResourceLocation getTextureLocation(T entity) {
		return renderer.getTextureLocation(entity);
	}

	public abstract void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing,
			float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch);

	protected static <T extends LivingEntity> void renderColoredCutoutModel(LegacyEntityModel<T> model, ResourceLocation texture,
			PoseStack poseStack, MultiBufferSource buffers, int light, T entity, int color) {
		model.renderToBuffer(poseStack, buffers.getBuffer(RenderTypes.entityCutout(texture)), light,
				LegacyMobRenderer.getOverlayCoords(entity, 0.0F), color);
	}

	protected static int noOverlay() {
		return OverlayTexture.NO_OVERLAY;
	}
}

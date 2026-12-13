package com.hbm_m.platform.legacy.client.entity;

import com.hbm_m.platform.legacy.client.MultiBufferSource;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.hbm_m.platform.legacy.client.item.ItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/**
 * [26.x] {@code HumanoidMobRenderer<T, M>} aus 1.21.1 mit Hand-Items und Rüstung (dort zusätzlich als
 * {@code HumanoidArmorLayer} angemeldet). Kopf-Items (Kürbisse, Köpfe, Blöcke) wie {@code CustomHeadLayer}, Köpfe dabei als Item; Elytren fehlen. Regel {@code mc26_mob_renderer}.
 */
public abstract class LegacyHumanoidMobRenderer<T extends Mob, M extends LegacyHumanoidModel<T>> extends LegacyMobRenderer<T, M> {

	protected LegacyHumanoidMobRenderer(EntityRendererProvider.Context context, M model, float shadowRadius) {
		super(context, model, shadowRadius);
		addLayer(new ArmorLayer<>(this, context));
		addLayer(new HandLayer<>(this));
		addLayer(new HeadLayer<>(this));
	}

	private static final class ArmorLayer<T extends Mob, M extends LegacyHumanoidModel<T>> extends LegacyRenderLayer<T, M> {

		private final ArmorModelSet<HumanoidModel<HumanoidRenderState>> models;
		private final EquipmentLayerRenderer renderer;

		private ArmorLayer(LegacyRenderLayerParent<T, M> parent, EntityRendererProvider.Context context) {
			super(parent);
			this.models = ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(),
					(ModelPart root) -> new HumanoidModel<HumanoidRenderState>(root));
			this.renderer = context.getEquipmentRenderer();
		}

		@Override
		public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing,
				float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
			SubmitNodeCollector collector = RecordingBufferSource.currentCollector();
			if (collector == null) return;
			HumanoidRenderState state = null;
			for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HEAD }) {
				ItemStack stack = entity.getItemBySlot(slot);
				Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
				if (equippable == null || equippable.assetId().isEmpty() || equippable.slot() != slot) continue;
				if (state == null) {
					state = getParentModel().createState(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
				}
				renderer.renderLayers(
						slot == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID,
						equippable.assetId().get(), models.get(slot), state, stack, poseStack, collector, light, 0);
			}
		}
	}

	/** Nicht tragbare Kopf-Items, Ablauf wie {@code CustomHeadLayer.translateToHead}. */
	private static final class HeadLayer<T extends Mob, M extends LegacyHumanoidModel<T>> extends LegacyRenderLayer<T, M> {

		private HeadLayer(LegacyRenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing,
				float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
			ItemStack stack = entity.getItemBySlot(EquipmentSlot.HEAD);
			if (stack.isEmpty()) return;
			Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
			if (equippable != null && equippable.assetId().isPresent() && equippable.slot() == EquipmentSlot.HEAD) return;
			poseStack.pushPose();
			getParentModel().head.translateAndRotate(poseStack);
			poseStack.translate(0.0F, -0.25F, 0.0F);
			poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
			poseStack.scale(0.625F, -0.625F, -0.625F);
			ItemRenderer.INSTANCE.renderStatic(entity, stack, ItemDisplayContext.HEAD, false, poseStack,
					buffers, entity.level(), light, OverlayTexture.NO_OVERLAY, entity.getId());
			poseStack.popPose();
		}
	}

	private static final class HandLayer<T extends Mob, M extends LegacyHumanoidModel<T>> extends LegacyRenderLayer<T, M> {

		private HandLayer(LegacyRenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing,
				float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
			boolean rightHanded = entity.getMainArm() == HumanoidArm.RIGHT;
			renderArm(poseStack, buffers, light, entity, entity.getMainHandItem(), !rightHanded);
			renderArm(poseStack, buffers, light, entity, entity.getOffhandItem(), rightHanded);
		}

		private void renderArm(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, ItemStack stack, boolean left) {
			if (stack.isEmpty()) return;
			poseStack.pushPose();
			M model = getParentModel();
			(left ? model.leftArm : model.rightArm).translateAndRotate(poseStack);
			poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
			poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
			poseStack.translate((left ? -1 : 1) / 16.0F, 0.125F, -0.625F);
			ItemRenderer.INSTANCE.renderStatic(entity, stack,
					left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, poseStack,
					buffers, entity.level(), light, OverlayTexture.NO_OVERLAY, entity.getId());
			poseStack.popPose();
		}
	}
}

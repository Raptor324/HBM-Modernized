package com.hbm_m.platform.legacy.client.entity;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm_m.platform.legacy.client.LegacyEntityRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

/**
 * [26.x] {@code MobRenderer}/{@code LivingEntityRenderer} aus 1.21.1 für die Mob-Renderer des Mods. Bildet den alten
 * {@code render}-Ablauf nach (Körperdrehung, {@code scale(-1,-1,1)}, {@code scale}-Hook, Modell-Animation,
 * {@code getRenderType}, Layer) und zeichnet über {@link LegacyEntityRenderer} in den Submit-Collector.
 * Stonecutter ersetzt {@code extends MobRenderer<} (Regel {@code mc26_mob_renderer}).
 *
 * <p>Nicht nachgebildet: Leinen-Rendering; Hand-Items und Rüstung siehe {@link LegacyHumanoidMobRenderer}.
 */
public abstract class LegacyMobRenderer<T extends LivingEntity, M extends LegacyEntityModel<T>> extends LegacyEntityRenderer<T>
		implements LegacyRenderLayerParent<T, M> {

	protected M model;
	protected final List<LegacyRenderLayer<T, M>> layers = new ArrayList<>();

	protected LegacyMobRenderer(EntityRendererProvider.Context context, M model, float shadowRadius) {
		super(context);
		this.model = model;
		this.shadowRadius = shadowRadius;
	}

	@Override
	public M getModel() {
		return model;
	}

	@Override
	public abstract ResourceLocation getTextureLocation(T entity);

	public final boolean addLayer(LegacyRenderLayer<T, M> layer) {
		return layers.add(layer);
	}

	@Override
	public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
			int packedLight) {
		poseStack.pushPose();
		model.attackTime = entity.getSwingAnimation(partialTick);
		model.riding = entity.isPassenger();
		model.young = entity.isBaby();

		float bodyRot = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
		float headRot = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
		float netHeadYaw = headRot - bodyRot;
		float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		float bob = getBob(entity, partialTick);

		setupRotations(entity, poseStack, bob, bodyRot, partialTick, entity.getScale());
		poseStack.scale(-1.0F, -1.0F, 1.0F);
		scale(entity, poseStack, partialTick);
		poseStack.translate(0.0F, -1.501F, 0.0F);

		float limbSpeed = 0.0F;
		float limbPos = 0.0F;
		if (!entity.isPassenger() && entity.isAlive()) {
			limbSpeed = Math.min(1.0F, entity.walkAnimation.speed(partialTick));
			limbPos = entity.walkAnimation.position(partialTick);
			if (entity.isBaby()) limbPos *= 3.0F;
		}

		model.prepareMobModel(entity, limbPos, limbSpeed, partialTick);
		model.setupAnim(entity, limbPos, limbSpeed, bob, netHeadYaw, headPitch);

		Minecraft mc = Minecraft.getInstance();
		boolean visible = !entity.isInvisible();
		boolean translucent = !visible && mc.player != null && !entity.isInvisibleTo(mc.player);
		boolean glowing = mc.shouldEntityAppearGlowing(entity);
		RenderType renderType = getRenderType(entity, visible, translucent, glowing);
		if (renderType != null) {
			VertexConsumer consumer = buffers.getBuffer(renderType);
			int overlay = getOverlayCoords(entity, getWhiteOverlayProgress(entity, partialTick));
			model.renderToBuffer(poseStack, consumer, packedLight, overlay, translucent ? 0x26FFFFFF : -1);
		}

		if (!entity.isSpectator()) {
			for (LegacyRenderLayer<T, M> layer : layers) {
				layer.render(poseStack, buffers, packedLight, entity, limbPos, limbSpeed, partialTick, bob, netHeadYaw,
						headPitch);
			}
		}
		poseStack.popPose();
	}

	protected @Nullable RenderType getRenderType(T entity, boolean visible, boolean translucent, boolean glowing) {
		ResourceLocation texture = getTextureLocation(entity);
		if (translucent) return RenderTypes.entityTranslucent(texture);
		if (visible) return model.renderType(texture);
		return glowing ? RenderTypes.outline(texture) : null;
	}

	public static int getOverlayCoords(LivingEntity entity, float whiteOverlayProgress) {
		return OverlayTexture.pack(OverlayTexture.u(whiteOverlayProgress), OverlayTexture.v(entity.hurtTime > 0 || entity.deathTime > 0));
	}

	protected boolean isShaking(T entity) {
		return entity.isFullyFrozen();
	}

	protected void setupRotations(T entity, PoseStack poseStack, float bob, float bodyRot, float partialTick, float scale) {
		if (isShaking(entity)) {
			bodyRot += (float) (Math.cos(entity.tickCount * 3.25F) * Math.PI * 0.4F);
		}
		if (!entity.hasPose(Pose.SLEEPING)) {
			poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyRot));
		}
		if (entity.deathTime > 0) {
			float f = (entity.deathTime + partialTick - 1.0F) / 20.0F * 1.6F;
			f = Math.min(1.0F, Mth.sqrt(f));
			poseStack.mulPose(Axis.ZP.rotationDegrees(f * getFlipDegrees(entity)));
		}
	}

	protected void scale(T entity, PoseStack poseStack, float partialTick) {}

	protected float getBob(T entity, float partialTick) {
		return entity.tickCount + partialTick;
	}

	protected float getFlipDegrees(T entity) {
		return 90.0F;
	}

	protected float getWhiteOverlayProgress(T entity, float partialTick) {
		return 0.0F;
	}
}

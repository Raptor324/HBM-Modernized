package com.hbm_m.platform.legacy.client.entity;

import java.util.function.Supplier;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

/**
 * [26.x] Vanilla model (render-state-based) behind the legacy {@link LegacyEntityModel} API: {@code setupAnim} populates
 * a render state with the legacy parameters and invokes the 26.x model. For {@code SilverfishModel}/{@code BlazeModel}
 * etc. (rule {@code mc26_mob_renderer}); humanoids go through {@link LegacyHumanoidModel}.
 */
public class LegacyStateModel<T extends LivingEntity, S extends LivingEntityRenderState> extends LegacyEntityModel<T> {

	protected final EntityModel<S> delegate;
	protected S state;

	public LegacyStateModel(EntityModel<S> delegate, Supplier<S> state) {
		super(delegate.renderType());
		this.delegate = delegate;
		this.state = state.get();
	}

	/** For vanilla models with {@code LivingEntityRenderState} or a superclass thereof (Silverfish, Blaze …). */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static <T extends LivingEntity> LegacyStateModel<T, LivingEntityRenderState> of(EntityModel<?> delegate) {
		return new LegacyStateModel<>((EntityModel) delegate, LivingEntityRenderState::new);
	}

	/** Transfers the legacy parameters into the render state; subclasses add their own fields. */
	protected void fillState(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
			float headPitch) {
		state.walkAnimationPos = limbSwing;
		state.walkAnimationSpeed = limbSwingAmount;
		state.ageInTicks = ageInTicks;
		state.yRot = netHeadYaw;
		state.xRot = headPitch;
		state.isBaby = young;
		state.deathTime = entity.deathTime;
		state.pose = entity.getPose();
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
			float headPitch) {
		fillState(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		delegate.setupAnim(state);
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int light, int overlay, int color) {
		delegate.renderToBuffer(poseStack, consumer, light, overlay, color);
	}
}

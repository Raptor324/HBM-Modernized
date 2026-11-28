package com.hbm_m.platform.legacy.client.entity;

import java.util.function.Supplier;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

/**
 * [26.x] Vanilla-Modell (Render-State-basiert) hinter der alten {@link LegacyEntityModel}-API: {@code setupAnim} füllt
 * einen Render-State mit den alten Parametern und ruft das 26er-Modell. Für {@code SilverfishModel}/{@code BlazeModel}
 * usw. (Regel {@code mc26_mob_renderer}); Humanoide über {@link LegacyHumanoidModel}.
 */
public class LegacyStateModel<T extends LivingEntity, S extends LivingEntityRenderState> extends LegacyEntityModel<T> {

	protected final EntityModel<S> delegate;
	protected final S state;

	public LegacyStateModel(EntityModel<S> delegate, Supplier<S> state) {
		super(delegate.renderType());
		this.delegate = delegate;
		this.state = state.get();
	}

	/** Für Vanilla-Modelle mit {@code LivingEntityRenderState} oder einer Oberklasse davon (Silverfish, Blaze …). */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static <T extends LivingEntity> LegacyStateModel<T, LivingEntityRenderState> of(EntityModel<?> delegate) {
		return new LegacyStateModel<>((EntityModel) delegate, LivingEntityRenderState::new);
	}

	/** Überträgt die alten Parameter in den Render-State; Unterklassen ergänzen eigene Felder. */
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

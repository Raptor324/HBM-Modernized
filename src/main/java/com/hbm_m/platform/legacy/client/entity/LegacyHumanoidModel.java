package com.hbm_m.platform.legacy.client.entity;

import java.util.function.Supplier;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.LivingEntity;

/**
 * [26.x] {@code HumanoidModel<T>} mit der alten API ({@code setupAnim(entity, …)}, Felder {@code head}…{@code leftLeg},
 * {@code rightArmPose}/{@code leftArmPose}, {@code crouching}). Intern ein 26er-{@link HumanoidModel} mit
 * {@link HumanoidRenderState}. Regel {@code mc26_mob_renderer}.
 */
public class LegacyHumanoidModel<T extends LivingEntity> extends LegacyStateModel<T, HumanoidRenderState> {

	public final ModelPart head, hat, body, rightArm, leftArm, rightLeg, leftLeg;
	public HumanoidModel.ArmPose rightArmPose = HumanoidModel.ArmPose.EMPTY;
	public HumanoidModel.ArmPose leftArmPose = HumanoidModel.ArmPose.EMPTY;
	public boolean crouching;

	public LegacyHumanoidModel(ModelPart root) {
		this(new HumanoidModel<>(root), HumanoidRenderState::new);
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	protected <S extends HumanoidRenderState> LegacyHumanoidModel(HumanoidModel<S> delegate, Supplier<S> state) {
		super((HumanoidModel) delegate, (Supplier) state);
		this.head = delegate.head;
		this.hat = delegate.hat;
		this.body = delegate.body;
		this.rightArm = delegate.rightArm;
		this.leftArm = delegate.leftArm;
		this.rightLeg = delegate.rightLeg;
		this.leftLeg = delegate.leftLeg;
	}

	/** Eigener Render-State, der bis zum Zeichnen gültig bleibt (Rüstungs-Layer). */
	public HumanoidRenderState createState(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
			float headPitch) {
		HumanoidRenderState shared = state;
		state = new HumanoidRenderState();
		fillState(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		HumanoidRenderState own = state;
		state = shared;
		return own;
	}

	@Override
	protected void fillState(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
			float headPitch) {
		super.fillState(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		state.rightArmPose = rightArmPose;
		state.leftArmPose = leftArmPose;
		state.isCrouching = crouching;
		state.isPassenger = riding;
		state.mainArm = entity.getMainArm();
		state.swingAnimation = attackTime;
	}
}

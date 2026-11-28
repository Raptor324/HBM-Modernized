package com.hbm_m.platform.legacy.client.entity;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.world.entity.Mob;

/**
 * [26.x] {@code AbstractZombieModel<T>} aus 1.21.1: Zombie-Armhaltung über {@link #isAggressive}. Intern ein 26er-
 * {@link ZombieModel}. Regel {@code mc26_mob_renderer}.
 */
public abstract class LegacyZombieModel<T extends Mob> extends LegacyHumanoidModel<T> {

	protected LegacyZombieModel(ModelPart root) {
		super(new ZombieModel<>(root), ZombieRenderState::new);
	}

	public abstract boolean isAggressive(T entity);

	@Override
	protected void fillState(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
			float headPitch) {
		super.fillState(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		if (state instanceof ZombieRenderState zombie) {
			zombie.isAggressive = isAggressive(entity);
		}
	}
}

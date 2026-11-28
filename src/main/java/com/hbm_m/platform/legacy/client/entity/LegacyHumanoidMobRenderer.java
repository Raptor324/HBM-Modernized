package com.hbm_m.platform.legacy.client.entity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Mob;

/**
 * [26.x] {@code HumanoidMobRenderer<T, M>} aus 1.21.1. Kopf-, Elytra- und Hand-Item-Layer von Vanilla fehlen noch
 * (TODO). Regel {@code mc26_mob_renderer}.
 */
public abstract class LegacyHumanoidMobRenderer<T extends Mob, M extends LegacyHumanoidModel<T>> extends LegacyMobRenderer<T, M> {

	protected LegacyHumanoidMobRenderer(EntityRendererProvider.Context context, M model, float shadowRadius) {
		super(context, model, shadowRadius);
	}
}

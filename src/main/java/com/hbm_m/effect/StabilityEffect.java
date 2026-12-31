package com.hbm_m.effect;

import net.minecraft.world.effect.MobEffectCategory;

/**
 * 1:1 port of {@code HbmPotion.stability} (1.7.10): pure marker effect. It protects against
 * digamma exposure ({@code ContaminationUtil.applyDigamma}, {@code ArmorUtil.checkForDigamma}).
 */
public class StabilityEffect extends HbmEffect {

    public StabilityEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xD0D0D0, 2, 1);
    }
}

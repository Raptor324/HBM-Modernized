package com.hbm_m.effect;

import net.minecraft.world.effect.MobEffectCategory;

/**
 * 1:1 port of {@code HbmPotion.potionsickness} (1.7.10): pure marker effect. While active,
 * taking the same pill again has no effect ({@code VersatileConfig}).
 */
public class PotionSicknessEffect extends HbmEffect {

    public PotionSicknessEffect() {
        super(MobEffectCategory.HARMFUL, 0xff8080, 3, 1);
    }
}

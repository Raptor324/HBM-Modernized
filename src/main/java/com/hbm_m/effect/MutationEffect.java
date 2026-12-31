package com.hbm_m.effect;

import net.minecraft.world.effect.MobEffectCategory;

/**
 * 1:1 port of {@code HbmPotion.mutation} (1.7.10): pure marker effect without its own tick.
 * Makes the wearer radiation-immune - evaluated in
 * {@link com.hbm_m.util.ContaminationUtil#isRadImmune}.
 */
public class MutationEffect extends HbmEffect {

    public MutationEffect() {
        // Original: registerPotion(..., isBad = false, ...)
        super(MobEffectCategory.BENEFICIAL, 0x800080, 2, 0);
    }
}

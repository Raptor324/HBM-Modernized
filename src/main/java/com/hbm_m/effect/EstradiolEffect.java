package com.hbm_m.effect;

import net.minecraft.world.effect.MobEffectCategory;

/**
 * 1:1 port of {@code HbmPotion.estradiol} (1.7.10): marker effect used with
 * {@code ModArmorFSB#reinforcedChest} to grant +5 DT / +5% DR against physical damage.
 */
public class EstradiolEffect extends HbmEffect {

    public EstradiolEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xEB2C2C, 8, 0);
    }
}

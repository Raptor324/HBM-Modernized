package com.hbm_m.effect;

import net.minecraft.world.effect.MobEffectCategory;

/**
 * 1:1 port of {@code HbmPotion.death} (1.7.10): pure marker effect that persists beyond
 * death ({@code PermaSyncHandler}).
 *
 * <p>The original registers it with {@code isBad = false} - despite its name it counts as a
 * beneficial effect. That is preserved here.</p>
 */
public class DeathEffect extends HbmEffect {

    public DeathEffect() {
        super(MobEffectCategory.HARMFUL, 0x111111, 4, 1);
    }
}

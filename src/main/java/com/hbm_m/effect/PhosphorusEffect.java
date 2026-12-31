package com.hbm_m.effect;

import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

import org.jetbrains.annotations.NotNull;
import com.hbm_m.platform.MobHooks;

/**
 * 1:1 port of {@code HbmPotion.phosphorus} (1.7.10): keeps the wearer continuously on fire.
 * The original calls {@code entity.setFire(1)} every tick.
 */
public class PhosphorusEffect extends HbmEffect {

    public PhosphorusEffect() {
        super(MobEffectCategory.HARMFUL, 0xFFFF00, 1, 1);
    }

    @Override
    protected boolean isReady(int duration, int amplifier) {
        return true;
    }

    @Override
    protected void tick(@NotNull LivingEntity entity, int amplifier) {
        com.hbm_m.platform.MobHooks.setSecondsOnFire(entity, 1);
    }
}

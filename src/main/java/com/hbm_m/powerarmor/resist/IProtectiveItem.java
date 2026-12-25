package com.hbm_m.powerarmor.resist;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 1:1 port of {@code com.hbm.items.IProtectiveItem} (1.7.10): held items that contribute
 * flat damage threshold (DT) and fractional damage resistance (DR) in {@link DamageResistanceHandler}.
 */
public interface IProtectiveItem {
    float[] getCurrentDTDR(ItemStack stack, LivingEntity entity, DamageSource damage, float amount, float pierceDT, float pierce);
}

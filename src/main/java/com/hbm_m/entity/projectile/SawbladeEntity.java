package com.hbm_m.entity.projectile;

import com.hbm_m.entity.ModEntities;
import com.hbm_m.item.ModItems;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1:1 {@code EntitySawblade}: the blade that flies out of an oversped sawmill. Behaves identically to the
 * Stirling gear ({@link CogEntity}: kills, bounces, explodes, remains lying) and returns a
 * {@code sawblade} when picked up.
 */
public class SawbladeEntity extends CogEntity {

    public SawbladeEntity(EntityType<? extends CogEntity> type, Level level) {
        super(type, level);
    }

    public static SawbladeEntity create(Level level, double x, double y, double z, Direction facing) {
        SawbladeEntity blade = new SawbladeEntity(ModEntities.SAWBLADE.get(), level);
        blade.setPos(x, y, z);
        blade.setOrientationValue(facing.ordinal());
        return blade;
    }

    @Override
    protected ItemStack pickupStack() {
        return new ItemStack(ModItems.SAWBLADE.get());
    }
}

package com.hbm_m.entity.missile;

import com.hbm_m.explosion.MissileWarheadEffects;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Стелс-ракета: не видна радару, корпус stealth.obj.
 */
public class MissileStealthEntity extends MissileBaseEntity {

    public MissileStealthEntity(EntityType<? extends MissileStealthEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean canBeDetectedByRadar() {
        return false;
    }

    @Override
    public api.hbm_m.entity.IRadarDetectable.RadarTargetType getTargetType() {
        return api.hbm_m.entity.IRadarDetectable.RadarTargetType.MISSILE_TIER1;
    }

    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> getDebris() {
        return java.util.List.of(new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.BOLT_STEEL.get(), 4));
    }

    @Override
    protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
        return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.ASH_MISC.get());
    }

    @Override
    protected void onMissileImpact(BlockPos pos) {
        if (level().isClientSide) {
            return;
        }
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            MissileWarheadEffects.warheadStealth(this, server, pos);
        }
    }
}

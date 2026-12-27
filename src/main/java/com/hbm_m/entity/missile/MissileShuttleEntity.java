package com.hbm_m.entity.missile;

import com.hbm_m.explosion.MissileWarheadEffects;
import com.hbm_m.item.ModItems;

import api.hbm_m.entity.IRadarDetectable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Шаттл-ракета (корпус shuttle.obj).
 */
public class MissileShuttleEntity extends MissileBaseEntity {

    public MissileShuttleEntity(EntityType<? extends MissileShuttleEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public IRadarDetectable.RadarTargetType getTargetType() {
        return IRadarDetectable.RadarTargetType.SHUTTLE;
    }

    @Override
    protected List<ItemStack> getDebris() {
        return List.of(
                com.hbm_m.item.material.ModMaterialItems.stack(com.hbm_m.item.material.ModMaterials.STEEL, com.hbm_m.item.material.MaterialShape.PLATE, 8),
                new ItemStack(ModItems.THRUSTER_MEDIUM.get(), 2),
                new ItemStack(ModItems.CANISTER_EMPTY.get(), 1),
                new ItemStack(net.minecraft.world.level.block.Blocks.GLASS_PANE, 2));
    }

    @Override
    protected ItemStack getDebrisRareDrop() {
        return new ItemStack(ModItems.MISSILE_GENERIC.get());
    }

    @Override
    protected void onMissileImpact(BlockPos pos) {
        if (level().isClientSide) {
            return;
        }
        // 1.7.10 EntityMissileShuttle: ExplosionNT(NOSOUND+NOPARTICLE, 20F, res 64) + rbmkmush(10)
        // + weapon.robin_explosion (4.0F, pitch (1.0+(rand-rand)*0.2)*0.7).
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            MissileWarheadEffects.warheadShuttle(this, server, pos);
        }
    }
}

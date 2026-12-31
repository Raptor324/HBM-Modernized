package com.hbm_m.entity.missile;



import api.hbm_m.entity.IRadarDetectable;

import com.hbm_m.explosion.ExplosionChaos;

import com.hbm_m.explosion.MissileWarheadEffects;

import net.minecraft.core.BlockPos;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.level.Level;



/**

 * Ракеты уровня 2 (корпус Strong).

 */

public abstract class MissileTier2 extends MissileBaseEntity {



    protected MissileTier2(EntityType<? extends MissileTier2> type, Level level) {

        super(type, level);

    }



    @Override

    public IRadarDetectable.RadarTargetType getTargetType() {

        return IRadarDetectable.RadarTargetType.MISSILE_TIER2;

    }

    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> getDebris() {
        return java.util.List.of(
                com.hbm_m.item.material.ModMaterialItems.stack(com.hbm_m.item.material.ModMaterials.STEEL, com.hbm_m.item.material.MaterialShape.PLATE, 10),
                com.hbm_m.item.material.ModMaterialItems.stack(com.hbm_m.item.material.ModMaterials.TITANIUM, com.hbm_m.item.material.MaterialShape.PLATE, 6),
                new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.THRUSTER_MEDIUM.get(), 1));
    }



    public static class MissileStrong extends MissileTier2 {

        public MissileStrong(EntityType<? extends MissileStrong> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {
            if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                MissileWarheadEffects.warheadTier2(this, server, pos, false);
            }
        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_GENERIC_MEDIUM.get());
        }

    }



    public static class MissileIncendiaryStrong extends MissileTier2 {

        public MissileIncendiaryStrong(EntityType<? extends MissileIncendiaryStrong> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                MissileWarheadEffects.warheadTier2(this, server, pos, true);
            }
            ExplosionChaos.flameDeath(level(), pos.getX(), pos.getY(), pos.getZ(), 25);

        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_INCENDIARY_MEDIUM.get());
        }

    }



    public static class MissileClusterStrong extends MissileTier2 {

        public MissileClusterStrong(EntityType<? extends MissileClusterStrong> type, Level level) {

            super(type, level);

            this.isCluster = true;

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            level().explode(this, getX(), getY(), getZ(), 15.0F, Level.ExplosionInteraction.BLOCK);

            ExplosionChaos.cluster(level(), getX(), getY(), getZ(), 50,
                    getYRot(), getXRot(), (float) Math.PI * 0.25F, (float) Math.PI * 0.25F, 1.0F);

        }



        @Override

        protected void cluster() {

            if (level().isClientSide || this.exploded) {

                return;

            }

            this.exploded = true;

            onMissileImpact(BlockPos.containing(getX(), getY(), getZ()));

            releaseChunkTicket();

            this.discard();

        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_CLUSTER_MEDIUM.get());
        }

    }



    public static class MissileBusterStrong extends MissileTier2 {

        public MissileBusterStrong(EntityType<? extends MissileBusterStrong> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            // 1:1 EntityMissileBusterStrong: 20x createExplosion(7.5F, true) nach unten, dann Partikel/Splitter/Truemmer je 8
            for (int i = 0; i < 20; i++) level().explode(this, getX(), getY() - i, getZ(), 7.5F, Level.ExplosionInteraction.BLOCK);
            com.hbm_m.explosion.ExplosionLarge.spawnParticles(level(), getX(), getY(), getZ(), 8);
            com.hbm_m.explosion.ExplosionLarge.spawnShrapnels(level(), getX(), getY(), getZ(), 8);
            com.hbm_m.explosion.ExplosionLarge.spawnRubble(level(), getX(), getY(), getZ(), 8);
        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_BUSTER_MEDIUM.get());
        }

    }



    public static class MissileEmpStrong extends MissileTier2 {

        public MissileEmpStrong(EntityType<? extends MissileEmpStrong> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            MissileWarheadEffects.empPulse(level(), getX(), getY(), getZ());

        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_GENERIC_MEDIUM.get());
        }

    }

}


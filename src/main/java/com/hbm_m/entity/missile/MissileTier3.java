package com.hbm_m.entity.missile;



import api.hbm_m.entity.IRadarDetectable;

import com.hbm_m.explosion.ExplosionChaos;

import com.hbm_m.explosion.MissileWarheadEffects;

import net.minecraft.core.BlockPos;

import net.minecraft.world.entity.EntityType;

import net.minecraft.world.level.Level;



/**

 * Ракеты уровня 3 (корпус Huge).

 */

public abstract class MissileTier3 extends MissileBaseEntity {



    protected MissileTier3(EntityType<? extends MissileTier3> type, Level level) {

        super(type, level);

    }



    @Override
    public IRadarDetectable.RadarTargetType getTargetType() {
        return IRadarDetectable.RadarTargetType.MISSILE_TIER3;
    }

    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> getDebris() {
        return java.util.List.of(
                com.hbm_m.item.material.ModMaterialItems.stack(com.hbm_m.item.material.ModMaterials.STEEL, com.hbm_m.item.material.MaterialShape.PLATE, 16),
                com.hbm_m.item.material.ModMaterialItems.stack(com.hbm_m.item.material.ModMaterials.TITANIUM, com.hbm_m.item.material.MaterialShape.PLATE, 10),
                new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.THRUSTER_LARGE.get(), 1));
    }

    @Override
    protected void spawnContrail() {
        net.minecraft.world.phys.Vec3 thrust = new net.minecraft.world.phys.Vec3(0.0D, 0.0D, 0.5D);
        thrust = thrust.yRot(-(this.getYRot() + 90.0F) * ((float) Math.PI / 180.0F));
        thrust = thrust.xRot(-this.getXRot() * ((float) Math.PI / 180.0F));
        thrust = thrust.yRot((this.getYRot() + 90.0F) * ((float) Math.PI / 180.0F));

        // -thrust.z in the y slot on the last two is what the original ships; kept for parity.
        spawnContrailWithOffset(thrust.x, thrust.y, thrust.z);
        spawnContrailWithOffset(-thrust.z, thrust.y, thrust.x);
        spawnContrailWithOffset(-thrust.x, -thrust.z, -thrust.z);
        spawnContrailWithOffset(thrust.z, -thrust.z, -thrust.x);
    }

    public static class MissileBurst extends MissileTier3 {

        public MissileBurst(EntityType<? extends MissileBurst> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {
            if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                MissileWarheadEffects.warheadTier3Large(this, server, pos, false);
            }
        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_GENERIC_LARGE.get());
        }

    }



    public static class MissileInferno extends MissileTier3 {

        public MissileInferno(EntityType<? extends MissileInferno> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            if (level() instanceof net.minecraft.server.level.ServerLevel server) {
                MissileWarheadEffects.warheadTier3Large(this, server, pos, true);
            }
            ExplosionChaos.burn(level(), pos.getX(), pos.getY(), pos.getZ(), 10);

            ExplosionChaos.flameDeath(level(), pos.getX(), pos.getY(), pos.getZ(), 25);

        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_INCENDIARY_LARGE.get());
        }

    }



    public static class MissileRain extends MissileTier3 {

        public MissileRain(EntityType<? extends MissileRain> type, Level level) {

            super(type, level);

            this.isCluster = true;

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            level().explode(this, getX(), getY(), getZ(), 25.0F, Level.ExplosionInteraction.BLOCK);

            ExplosionChaos.cluster(level(), getX(), getY(), getZ(), 100,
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
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_CLUSTER_LARGE.get());
        }

    }



    public static class MissileDrill extends MissileTier3 {

        public MissileDrill(EntityType<? extends MissileDrill> type, Level level) {

            super(type, level);

        }



        @Override

        protected void onMissileImpact(BlockPos pos) {

            if (level().isClientSide) {

                return;

            }

            // 1:1 EntityMissileDrill: 30x ExplosionNT(10F, ERRODE) nach unten, Partikel 25, Splitter 12, jolt(10, 50, 1)
            for (int i = 0; i < 30; i++) {
                com.hbm_m.explosion.ExplosionNT explosion = new com.hbm_m.explosion.ExplosionNT(level(), this, getX(), getY() - i, getZ(), 10F);
                explosion.addAllAttrib(com.hbm_m.explosion.ExplosionNT.ExAttrib.ERRODE);
                explosion.explode();
            }
            com.hbm_m.explosion.ExplosionLarge.spawnParticles(level(), getX(), getY(), getZ(), 25);
            com.hbm_m.explosion.ExplosionLarge.spawnShrapnels(level(), getX(), getY(), getZ(), 12);
            com.hbm_m.explosion.ExplosionLarge.jolt(level(), getX(), getY(), getZ(), 10, 50, 1);
        }

        @Override
        protected net.minecraft.world.item.ItemStack getDebrisRareDrop() {
            return new net.minecraft.world.item.ItemStack(com.hbm_m.item.ModItems.WARHEAD_BUSTER_LARGE.get());
        }

    }

}


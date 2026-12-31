package com.hbm_m.compat.sbw;

import java.util.Optional;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import com.atsuishio.superbwarfare.client.particle.BulletDecalOption;
import com.atsuishio.superbwarfare.entity.OBBEntity;
import com.atsuishio.superbwarfare.entity.mixin.OBBHitter;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.atsuishio.superbwarfare.init.ModParticleTypes;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.atsuishio.superbwarfare.tools.OBB;
import com.atsuishio.superbwarfare.tools.ParticleTool;
import com.hbm_m.entity.projectile.EntityBulletBaseMK4;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.hbm_m.powerarmor.resist.DamageResistanceHandler.DamageClass;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Isolated SuperbWarfare projectile/vehicle physics bridge for NTM SEDNA bullets and beams.
 * Only classloaded when {@link SbwCompat#isLoaded()} is {@code true}.
 */
public final class SbwBulletCompat {

    private SbwBulletCompat() { }

    public static boolean isObbVehicle(Entity entity) {
        return entity instanceof OBBEntity obb && !obb.enableAABB();
    }

    public static boolean isVehicle(Entity entity) {
        return entity instanceof VehicleEntity;
    }

    public static void damageVehiclesFromMine(net.minecraft.world.level.Level level, BlockPos pos,
                                              float radius, float baseDamage) {
        if (level.isClientSide || radius <= 0.0F || baseDamage <= 0.0F) {
            return;
        }
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 0.5D;
        double cz = pos.getZ() + 0.5D;
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(pos).inflate(radius);
        java.util.List<VehicleEntity> vehicles = level.getEntitiesOfClass(VehicleEntity.class, box);
        if (vehicles.isEmpty()) {
            return;
        }
        var mineDamage = ModDamageTypes.causeMineDamage(level.registryAccess(), null);
        for (VehicleEntity vehicle : vehicles) {
            if (!vehicle.isAlive() || vehicle.isRemoved()) {
                continue;
            }
            net.minecraft.world.phys.AABB vBox = vehicle.getBoundingBox();
            double dx = (vBox.minX <= cx && vBox.maxX >= cx) ? 0.0D : Math.min(Math.abs(vBox.minX - cx), Math.abs(vBox.maxX - cx));
            double dy = (vBox.minY <= cy && vBox.maxY >= cy) ? 0.0D : Math.min(Math.abs(vBox.minY - cy), Math.abs(vBox.maxY - cy));
            double dz = (vBox.minZ <= cz && vBox.maxZ >= cz) ? 0.0D : Math.min(Math.abs(vBox.minZ - cz), Math.abs(vBox.maxZ - cz));
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > radius) {
                continue;
            }
            float falloff = Mth.clamp(1.0F - (float) (dist / radius), 0.15F, 1.0F);
            vehicle.hurt(mineDamage, baseDamage * falloff);
            if (vehicle.isAlive() && !vehicle.isRemoved() && baseDamage >= 100.0F) {
                double impulse = Mth.clamp((baseDamage / 400.0F) * falloff, 0.15F, 0.75F);
                vehicle.setDeltaMovement(vehicle.getDeltaMovement().add(0.0D, impulse, 0.0D));
            }
        }
    }

    @Nullable
    public static Vec3 clipObbVehicle(Entity projectile, Entity target, Vec3 start, Vec3 end) {
        if (!(target instanceof OBBEntity obbEntity) || obbEntity.enableAABB()) {
            return null;
        }
        Vector3d startV = OBB.vec3ToVector3d(start);
        Vector3d endV = OBB.vec3ToVector3d(end);
        Vector3d bestHit = null;
        OBB.Part bestPart = null;
        double bestDistSq = Double.MAX_VALUE;

        for (OBB obb : obbEntity.getOBBs()) {
            if (obb.part == OBB.Part.COLLISION) {
                continue;
            }
            Optional<Vector3d> hit = obb.clip(startV, endV);
            if (hit.isPresent()) {
                double dSq = hit.get().distanceSquared(startV);
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    bestHit = hit.get();
                    bestPart = obb.part;
                }
            }
        }

        if (bestHit == null) {
            return null;
        }

        if (bestPart != null) {
            OBBHitter.getInstance(projectile).sbw$setCurrentHitPart(bestPart);
        }
        return OBB.vector3dToVec3(bestHit);
    }

    /**
     * Resolves {@code [bypassRate, damageScale]} against armored SBW vehicles based on the
     * actual NTM caliber and ammunition nomenclature (pistol/SMG/rifle/50BMG/DU/AP/HEAT/etc.).
     */
    private static void resolveVehiclePenetration(@Nullable BulletConfig config, float[] out) {
        out[0] = 0.0F; // bypassRate
        out[1] = 0.35F; // damageScale
        if (config == null) {
            return;
        }
        if (config.dmgClass == DamageClass.LASER) {
            out[0] = 0.75F;
            out[1] = 1.0F;
            return;
        }
        if (config.dmgClass == DamageClass.PLASMA
                || config.dmgClass == DamageClass.SUBATOMIC
                || config.dmgClass == DamageClass.MICROWAVE) {
            out[0] = 0.90F;
            out[1] = 1.0F;
            return;
        }
        if (config.dmgClass == DamageClass.EXPLOSIVE) {
            out[0] = 0.85F;
            out[1] = 1.0F;
            return;
        }

        String ammoPath = "";
        if (config.ammo != null && config.ammo.getItem() != null) {
            ammoPath = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(config.ammo.getItem()).getPath();
        }

        // Anti-tank / 40mm / Rockets / Nukes / Railgun / Tau
        if (ammoPath.contains("g40_heat") || ammoPath.contains("rocket_heat")
                || ammoPath.contains("bmg50_sm") || ammoPath.contains("folly_")
                || ammoPath.contains("coil_") || ammoPath.contains("tau_")
                || ammoPath.contains("nuke_")) {
            out[0] = 1.25F;
            out[1] = 1.15F;
            return;
        }
        if (ammoPath.contains("g40_") || ammoPath.contains("rocket_")) {
            out[0] = 0.90F;
            out[1] = 1.0F;
            return;
        }

        // Heavy .50 BMG / 10ga DU / .75 Bolt / 35-800
        if (ammoPath.contains("bmg50_du") || ammoPath.contains("g10_du") || ammoPath.contains("p35_800")) {
            out[0] = 1.00F;
            out[1] = 1.00F;
            return;
        }
        if (ammoPath.contains("bmg50_ap") || ammoPath.contains("bmg50_black") || ammoPath.contains("b75")) {
            out[0] = 0.65F;
            out[1] = 0.85F;
            return;
        }
        if (ammoPath.contains("bmg50_he")) {
            out[0] = 0.55F;
            out[1] = 0.85F;
            return;
        }
        if (ammoPath.contains("bmg50_")) {
            out[0] = 0.10F;
            out[1] = 0.55F;
            return;
        }

        // Rifle calibers (7.62mm & 5.56mm): only 7.62 DU penetrates with heavy damage penalty
        if (ammoPath.contains("r762_du")) {
            out[0] = 0.25F;
            out[1] = 0.35F;
            return;
        }
        if (ammoPath.contains("r762_he")) {
            out[0] = 0.35F;
            out[1] = 0.50F;
            return;
        }
        if (ammoPath.contains("r762_") || ammoPath.contains("r556_")) {
            out[0] = 0.0F;
            out[1] = 0.40F;
            return;
        }

        // Explosive shotgun slugs
        if (ammoPath.contains("g12_explosive") || ammoPath.contains("g10_explosive")) {
            out[0] = 0.40F;
            out[1] = 0.65F;
            return;
        }

        // Pistol / SMG / Revolver / Buckshot (9mm, .45, .22, .357, .44, 12ga, 10ga, stone):
        // NEVER penetrates armored vehicles even with AP rounds
        if (ammoPath.contains("p9_") || ammoPath.contains("p22_") || ammoPath.contains("p45_")
                || ammoPath.contains("m357_") || ammoPath.contains("m44_")
                || ammoPath.contains("g12_") || ammoPath.contains("g10_")
                || ammoPath.contains("stone")) {
            out[0] = 0.0F;
            out[1] = 0.25F;
            return;
        }

        // Fallback for custom / turret rounds without standard enum path
        if (config.armorPiercingPercent < 0.0F) {
            out[0] = 0.0F;
            out[1] = 0.25F;
        } else {
            float dtFactor = Math.min(1.0F, Math.max(0.0F, config.armorThresholdNegation) / 25.0F);
            float apFactor = Math.max(0.0F, config.armorPiercingPercent) * 2.0F;
            out[0] = Math.min(1.25F, dtFactor * 0.50F + apFactor * 0.50F);
            out[1] = 0.80F;
        }
    }

    public static float computeBypassRate(@Nullable BulletConfig config) {
        float[] tmp = new float[2];
        resolveVehiclePenetration(config, tmp);
        return tmp[0];
    }

    static void armorParticles(net.minecraft.world.level.Level level, Vec3 hitPos, @Nullable BulletConfig config) {
        if (level instanceof ServerLevel serverLevel) {
            ParticleTool.sendParticle(serverLevel, ModParticleTypes.FIRE_STAR.get(),
                    hitPos.x, hitPos.y, hitPos.z, 2, 0.0D, 0.0D, 0.0D, 0.2D, false);
            ParticleTool.sendParticle(serverLevel, ParticleTypes.SMOKE,
                    hitPos.x, hitPos.y, hitPos.z, 2, 0.0D, 0.0D, 0.0D, 0.01D, false);
            if (isThermalOrEnergy(config)) {
                ParticleTool.sendParticle(serverLevel, ParticleTypes.LAVA,
                        hitPos.x, hitPos.y, hitPos.z, 3, 0.05D, 0.05D, 0.05D, 0.4D, false);
            }
        }
    }

    public static boolean handleVehicleHit(Entity projectile, @Nullable LivingEntity shooter,
                                           @Nullable BulletConfig config, float damage,
                                           Entity target, Vec3 hitPos, boolean canPenetrate) {
        if (!(target instanceof VehicleEntity vehicle)) {
            return false;
        }

        if (projectile.level() instanceof ServerLevel serverLevel) {
            RandomSource rand = serverLevel.random;
            serverLevel.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                    ModSounds.HIT.get(), SoundSource.PLAYERS, 1.0F, 0.95F + rand.nextFloat() * 0.1F);
            armorParticles(serverLevel, hitPos, config);
        }

        RegistryAccess regAccess = projectile.level().registryAccess();
        float prevHealth = vehicle.getHealth();
        vehicle.invulnerableTime = 0;

        float[] pen = new float[2];
        resolveVehiclePenetration(config, pen);
        float bypassRate = pen[0];
        float scaledDamage = damage * pen[1];

        DamageClass dmgClass = config != null ? config.dmgClass : DamageClass.PHYSICAL;
        if (dmgClass == DamageClass.LASER) {
            vehicle.hurt(ModDamageTypes.causeLaserDamage(regAccess, projectile, shooter), scaledDamage);
        } else if (dmgClass == DamageClass.EXPLOSIVE) {
            vehicle.hurt(ModDamageTypes.causeProjectileHitDamage(regAccess, projectile, shooter), scaledDamage);
        } else {
            float clamped = Mth.clamp(bypassRate, 0.0F, 1.0F);
            float absDmg = scaledDamage * clamped;
            float normDmg = scaledDamage * (1.0F - clamped);

            if (absDmg > 0.0F) {
                vehicle.hurt(ModDamageTypes.causeGunFireAbsoluteDamage(regAccess, projectile, shooter), absDmg);
                if (bypassRate > 1.0F) {
                    vehicle.invulnerableTime = 0;
                    vehicle.hurt(ModDamageTypes.causeGunFireAbsoluteDamage(regAccess, projectile, shooter),
                            absDmg * (bypassRate - 1.0F) * 0.5F);
                }
            }
            if (normDmg > 0.0F) {
                vehicle.invulnerableTime = 0;
                vehicle.hurt(ModDamageTypes.causeGunFireDamage(regAccess, projectile, shooter), normDmg);
            }
        }

        float dealt = Math.max(0.0F, prevHealth - vehicle.getHealth());
        if (dealt > 0.0F) {
            OBB.Part hitPart = OBBHitter.getInstance(projectile).sbw$getCurrentHitPart();
            if (hitPart != null) {
                switch (hitPart) {
                    case TURRET -> vehicle.setTurretHealth(vehicle.getTurretHealth() - dealt);
                    case WHEEL_LEFT -> vehicle.setLeftWheelHealth(vehicle.getLeftWheelHealth() - dealt);
                    case WHEEL_RIGHT -> vehicle.setRightWheelHealth(vehicle.getRightWheelHealth() - dealt);
                    case MAIN_ENGINE -> vehicle.setMainEngineHealth(vehicle.getMainEngineHealth() - dealt);
                    case SUB_ENGINE -> vehicle.setSubEngineHealth(vehicle.getSubEngineHealth() - dealt);
                    default -> { }
                }
            }
        }

        if (projectile instanceof EntityBulletBaseMK4 bullet) {
            if (config != null && config.damageFalloffByPen) {
                bullet.damage -= dealt * 0.5F;
            }
            boolean overPenetrated = canPenetrate && bypassRate >= 1.0F && dealt > 0.0F && bullet.damage > 0.0F;
            if (!overPenetrated) {
                bullet.setPosition(hitPos.x, hitPos.y, hitPos.z);
                bullet.setDead();
            }
        }
        return true;
    }

    public static void onLivingHit(Entity projectile, @Nullable LivingEntity shooter,
                                   @Nullable BulletConfig config, LivingEntity victim,
                                   Vec3 hitPos, boolean headshot) {
        if (!(projectile.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        RandomSource rand = serverLevel.random;
        serverLevel.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                ModSounds.MELEE_HIT.get(), SoundSource.PLAYERS, 0.85F, 0.9F + rand.nextFloat() * 0.2F);

        if (shooter instanceof ServerPlayer sp && shooter != victim) {
            sp.playNotifySound(headshot ? ModSounds.HEADSHOT.get() : ModSounds.INDICATION.get(),
                    SoundSource.PLAYERS, 0.85F, 1.0F);
        }

        if (isThermalOrEnergy(config)) {
            ParticleTool.sendParticle(serverLevel, ParticleTypes.LAVA,
                    hitPos.x, hitPos.y, hitPos.z, 2, 0.05D, 0.05D, 0.05D, 0.35D, false);
        }
    }

    public static void onBlockHit(Entity projectile, @Nullable BulletConfig config,
                                  BlockPos pos, Vec3 hitPos, Direction face, boolean ricocheted) {
        if (!(projectile.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockState state = serverLevel.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        RandomSource rand = serverLevel.random;

        float r = 0.2F, g = 0.2F, b = 0.2F;
        if (isThermalOrEnergy(config)) {
            r = 0.95F; g = 0.35F; b = 0.05F;
        } else if (computeBypassRate(config) >= 0.6F) {
            r = 0.9F; g = 0.1F; b = 0.0F;
        }
        ParticleTool.sendParticle(serverLevel, new BulletDecalOption(face, pos, r, g, b),
                hitPos.x, hitPos.y, hitPos.z, 1, 0.0D, 0.0D, 0.0D, 0.0D, true);

        double nx = face.getStepX();
        double ny = face.getStepY();
        double nz = face.getStepZ();
        BlockParticleOption blockChip = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < 5; i++) {
            double vx = nx + (rand.nextDouble() - 0.5D) * 0.7D;
            double vy = ny + (rand.nextDouble() - 0.5D) * 0.7D;
            double vz = nz + (rand.nextDouble() - 0.5D) * 0.7D;
            ParticleTool.sendParticle(serverLevel, blockChip,
                    hitPos.x, hitPos.y, hitPos.z, 0, vx, vy, vz, 0.35D, false);
        }
        for (int i = 0; i < 2; i++) {
            double vx = nx + (rand.nextDouble() - 0.5D) * 0.35D;
            double vy = ny + (rand.nextDouble() - 0.5D) * 0.35D;
            double vz = nz + (rand.nextDouble() - 0.5D) * 0.35D;
            ParticleTool.sendParticle(serverLevel, ParticleTypes.SMOKE,
                    hitPos.x, hitPos.y, hitPos.z, 0, vx, vy, vz, 0.05D, false);
        }

        //? if < 1.21.1 {
        SoundType soundType = state.getSoundType();
        //?} else {
        /*SoundType soundType = state.getSoundType(serverLevel, pos, projectile);
        *///?}
        boolean isMetal = soundType == SoundType.METAL
                || soundType == SoundType.ANVIL
                || soundType == SoundType.CHAIN
                || soundType == SoundType.COPPER
                || soundType == SoundType.NETHERITE_BLOCK;

        if (isMetal || ricocheted) {
            for (int i = 0; i < 3; i++) {
                double vx = nx + (rand.nextDouble() - 0.5D) * 1.1D;
                double vy = ny + (rand.nextDouble() - 0.5D) * 1.1D;
                double vz = nz + (rand.nextDouble() - 0.5D) * 1.1D;
                ParticleTool.sendParticle(serverLevel, ModParticleTypes.FIRE_STAR.get(),
                        hitPos.x, hitPos.y, hitPos.z, 0, vx, vy, vz, 0.2D + rand.nextDouble() * 0.1D, false);
            }
            serverLevel.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                    ModSounds.HIT.get(), SoundSource.BLOCKS, 1.5F, 0.95F + rand.nextFloat() * 0.1F);
        } else {
            serverLevel.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                    soundType.getBreakSound(), SoundSource.AMBIENT, 0.75F, 1.0F);
            serverLevel.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                    ModSounds.LAND.get(), SoundSource.BLOCKS, 0.7F, 1.0F);
        }

        if (isThermalOrEnergy(config)) {
            ParticleTool.sendParticle(serverLevel, ParticleTypes.LAVA,
                    hitPos.x, hitPos.y, hitPos.z, 3, 0.05D, 0.05D, 0.05D, 0.4D, false);
        }
    }

    private static boolean isThermalOrEnergy(@Nullable BulletConfig config) {
        if (config == null) {
            return false;
        }
        return config.dmgClass == DamageClass.FIRE
                || config.dmgClass == DamageClass.PLASMA
                || config.dmgClass == DamageClass.LASER;
    }
}

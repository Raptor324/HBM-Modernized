package com.hbm_m.entity.vehicle;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.projectile.EntityBulletBaseMK4;
import com.hbm_m.item.weapon.sedna.BulletConfig;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Zielen und Schiessen, gemeinsam fuer alle Fahrzeuge. */
public final class Gunnery {

    private Gunnery() {
    }

    /** Der Punkt, auf den der Spieler schaut. */
    public static Vec3 aimPoint(VehicleEntity vehicle, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 far = eye.add(player.getLookAngle().scale(range));
        HitResult hit = vehicle.level().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, vehicle));
        return hit.getType() == HitResult.Type.MISS ? far : hit.getLocation();
    }

    /** Kurs in Grad nach Minecraft-Konvention. */
    public static float yawOf(Vec3 path) {
        return (float) Math.toDegrees(Math.atan2(-path.x, path.z));
    }

    /** Neigung in Grad, nach unten positiv. */
    public static float pitchOf(Vec3 path) {
        return (float) -Math.toDegrees(Math.atan2(path.y, Math.sqrt(path.x * path.x + path.z * path.z)));
    }

    /** Dreht einen Winkel auf dem kuerzesten Weg weiter. */
    public static float turn(float from, float to, float step) {
        return Mth.wrapDegrees(from + Mth.clamp(Mth.degreesDifference(from, to), -step, step));
    }

    public static void fire(ServerLevel server, VehicleEntity hull, @Nullable LivingEntity shooter, BulletConfig config,
                            float damage, float spread, Vec3 muzzle, Vec3 direction) {
        Vec3 start = clearOf(hull, muzzle, direction);
        EntityBulletBaseMK4 round = new EntityBulletBaseMK4(server, shooter, config, damage, spread,
                start.x, start.y, start.z, direction.x, direction.y, direction.z);
        round.xo = start.x;
        round.yo = start.y;
        round.zo = start.z;
        server.addFreshEntity(round);
    }

    /** Schiebt den Startpunkt aus den eigenen Trefferkoerpern heraus, sonst trifft das Geschoss das Fahrzeug selbst. */
    public static Vec3 clearOf(VehicleEntity hull, Vec3 start, Vec3 direction) {
        Vec3 point = start;
        for (int i = 0; i < 60 && inside(hull, point); i++) {
            point = point.add(direction.scale(0.5D));
        }
        return point;
    }

    private static boolean inside(VehicleEntity hull, Vec3 point) {
        if (hull.getBoundingBox().inflate(0.5D).contains(point)) {
            return true;
        }
        for (VehiclePart part : hull.getParts()) {
            AABB box = part.getBoundingBox().inflate(0.5D);
            if (box.contains(point)) {
                return true;
            }
        }
        return false;
    }

    /** Muendungsfeuer beim Client. */
    public static void flash(Level level, Vec3 muzzle, Vec3 direction, Vec3 drift, int flames, double force) {
        for (int i = 0; i < flames; i++) {
            double speed = force * (0.4D + level.random.nextDouble() * 0.6D);
            double blur = force * 0.12D;
            level.addParticle(i % 4 == 3 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z,
                    drift.x + direction.x * speed + level.random.nextGaussian() * blur,
                    drift.y + direction.y * speed + level.random.nextGaussian() * blur,
                    drift.z + direction.z * speed + level.random.nextGaussian() * blur);
        }
    }

    /** Abgasstrahl einer startenden Rakete. */
    public static void backblast(Level level, Vec3 at, Vec3 back, int count) {
        for (int i = 0; i < count; i++) {
            double speed = 0.1D + level.random.nextDouble() * 0.5D;
            level.addParticle(i % 3 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z,
                    back.x * speed + level.random.nextGaussian() * 0.05D,
                    back.y * speed + level.random.nextGaussian() * 0.05D,
                    back.z * speed + level.random.nextGaussian() * 0.05D);
        }
    }
}

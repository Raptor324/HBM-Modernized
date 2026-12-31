package com.hbm_m.entity.missile;

import java.util.Set;

import javax.annotation.Nullable;

import api.hbm_m.entity.IRadarDetectable;
import com.hbm_m.blockentity.machines.MachineRadarBlockEntity;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.explosion.MissileWarheadEffects;
import com.hbm_m.particle.explosions.basic.ExplosionParticleUtils;
import com.hbm_m.server.missile.MissileTrackBroadcaster;
import com.hbm_m.server.radar.RadarGuidanceRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Reworked Anti-Ballistic Missile (ABM) interceptor.
 *
 * <p>Three-phase interception:
 * <ol>
 *   <li><b>Vertical clearance</b> ({@code 0..CLEARANCE_TICKS}): launches straight up out of the pad.</li>
 *   <li><b>Smooth pitch-over &amp; lofted mid-course</b>: steers toward a ballistic lead prediction
 *       using aerodynamic G-load turn-rate limits. With an active, unjammed radar datalink, targets
 *       are acquired across the radar's full horizontal range with no upper altitude ceiling, salvoes
 *       are deconflicted across multiple ABMs, and INS drift is periodically reset.</li>
 *   <li><b>Terminal homing</b> ({@code dist < TERMINAL_SEEKER_RANGE}): onboard seeker damps remaining
 *       INS drift while the target stays within the {@code ±65°} forward cone. Unfavorable angles or
 *       excessive INS drift cause a realistic overshoot and mid-air self-destruct.</li>
 * </ol>
 */
public class MissileAntiBallisticEntity extends MissileBaseEntity {

    /** Base motion vector magnitude (inherited base tick multiplies motion by {@code velocity}). */
    public static final double BASE_SPEED = 1.5D;
    /** Cruise velocity multiplier (1.5 * 7.5 = 11.25 blocks/tick). */
    private static final double MAX_VELOCITY = 7.5D;
    private static final double VELOCITY_STEP_CLEARANCE = 0.08D;
    private static final double VELOCITY_STEP_CRUISE = 0.11D;

    private static final int CLEARANCE_TICKS = 12;
    private static final int FUZE_ARM_TICKS = 15;
    private static final int GROUND_SAFE_TICKS = 30;
    private static final double GROUND_SAFE_ALTITUDE = 35.0D;

    /** Proximity kill radius (blocks). */
    private static final double PROXIMITY_KILL = 10.0D;
    /** Extra radius for guaranteed air-burst damage to missile entities. */
    private static final double PROXIMITY_KILL_PADDING = 3.0D;
    private static final float PROXIMITY_BLAST = 15.0F;
    private static final float IMPACT_BLAST = 20.0F;

    /** Autonomous acquisition radius when no active radar datalink is available. */
    private static final double AUTONOMOUS_SEARCH_RADIUS = 800.0D;
    /** Onboard terminal seeker activation distance. */
    private static final double TERMINAL_SEEKER_RANGE = 180.0D;
    /** Seeker forward gimbal half-angle. */
    private static final double SEEKER_HALF_ANGLE_RAD = Math.toRadians(65.0D);
    /** Overshoot loss-of-lock angle after a close pass. */
    private static final double OVERSHOOT_ANGLE_RAD = Math.toRadians(75.0D);
    private static final double OVERSHOOT_ARM_DIST = 80.0D;

    /** Pitch-over angular rate cap (rad/tick). */
    private static final double PITCH_OVER_TURN_RAD = Math.toRadians(5.0D);
    /** Mid-course / terminal maximum fin turn rate (rad/tick). */
    private static final double MAX_FIN_TURN_RAD = Math.toRadians(8.5D);
    /** Lateral acceleration cap (blocks/tick^2) for dynamic G-limit {@code a_max / v}. */
    private static final double MAX_LAT_ACCEL = 1.35D;
    /** Early pitch-over lasts until this activation tick. */
    private static final int PITCH_OVER_END_TICK = 32;

    /** INS drift parameters (smooth systematic error, not jittery white noise). */
    private static final double INS_DRIFT_MIN = 0.06D;
    private static final double INS_DRIFT_MAX = 0.13D;
    private static final double INS_RANDOM_WALK = 0.008D;
    private static final double INS_TERMINAL_DAMP = 0.72D;
    private static final int RADAR_DATALINK_INTERVAL = 5;

    /** Self-destruct / lifetime guards. */
    private static final int NO_TARGET_SELF_DESTRUCT_TICKS = 160;
    private static final int MISSED_SELF_DESTRUCT_TICKS = 45;
    private static final int MAX_TOTAL_LIFETIME = 1600;
    private static final double MAX_ALTITUDE_NO_TARGET = 2_000.0D;
    private static final double MAX_ALTITUDE_ABOVE_LAUNCH_NO_TARGET = 1_800.0D;

    /** Maximum prediction horizon for ballistic target simulation (ticks). */
    private static final double MAX_LEAD_TICKS = 160.0D;

    /** Current target entity. */
    public Entity tracking;

    // IMPORTANT: do NOT shadow MissileBaseEntity#velocity — base tick() reads it directly.
    protected int activationTimer = 0;

    @Nullable
    private BlockPos guidingRadarPos;
    private double launchY;
    private int noTargetTicks;
    private int missedTicks;
    private boolean hasPassedTarget;
    private boolean shockwaveSpawned;
    private double minDistToTarget = Double.POSITIVE_INFINITY;
    private double prevDistToTarget = Double.POSITIVE_INFINITY;
    private Vec3 insError = Vec3.ZERO;
    @Nullable
    private Vec3 insDriftVel;

    public MissileAntiBallisticEntity(EntityType<? extends MissileAntiBallisticEntity> type, Level level) {
        super(type, level);
        this.launchY = this.getY();
        this.setDeltaMovement(0.0D, BASE_SPEED, 0.0D);
    }

    public MissileAntiBallisticEntity(Level level) {
        this(ModEntities.MISSILE_ANTI_BALLISTIC.get(), level);
    }

    public void setGuidingRadar(@Nullable BlockPos pos) {
        this.guidingRadarPos = pos == null ? null : pos.immutable();
    }

    @Nullable
    public BlockPos getGuidingRadar() {
        return this.guidingRadarPos;
    }

    /** Assigns an initial target via the guiding radar right at launch (salvo deconfliction). */
    public void acquireInitialTarget(ServerLevel server, MachineRadarBlockEntity radar) {
        MissileBaseEntity tgt = RadarGuidanceRegistry.selectTargetForRadar(
                server, radar, this, this.getX(), this.getY(), this.getZ());
        if (tgt != null) {
            this.tracking = tgt;
            this.minDistToTarget = Double.POSITIVE_INFINITY;
            this.prevDistToTarget = Double.POSITIVE_INFINITY;
        }
    }

    @Override
    protected void serverTickLogic() {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }

        // 1. Vertical clearance phase: straight up out of the pad.
        if (this.activationTimer < CLEARANCE_TICKS) {
            this.activationTimer++;
            if (this.velocity < MAX_VELOCITY) {
                this.velocity = Math.min(MAX_VELOCITY, this.velocity + VELOCITY_STEP_CLEARANCE);
            }
            this.setDeltaMovement(0.0D, BASE_SPEED, 0.0D);
            return;
        }

        // 2. Cruise velocity ramp & hard lifetime guard.
        this.activationTimer++;
        if (this.velocity < MAX_VELOCITY) {
            this.velocity = Math.min(MAX_VELOCITY, this.velocity + VELOCITY_STEP_CRUISE);
        }
        if (this.tickCount > MAX_TOTAL_LIFETIME) {
            this.selfDestructInAir(server);
            return;
        }

        // 3. Overshoot / missed state: avoid comical 180-degree loops.
        if (this.hasPassedTarget) {
            this.missedTicks++;
            MissileBaseEntity opportunistic = this.findOpportunisticForwardTarget(server);
            if (opportunistic != null) {
                this.tracking = opportunistic;
                this.hasPassedTarget = false;
                this.missedTicks = 0;
                this.noTargetTicks = 0;
                this.minDistToTarget = Double.POSITIVE_INFINITY;
                this.prevDistToTarget = Double.POSITIVE_INFINITY;
            } else {
                Vec3 coast = this.getDeltaMovement();
                double lenSq = coast.lengthSqr();
                if (lenSq > 1.0E-8D) {
                    Vec3 drooped = new Vec3(coast.x, coast.y - 0.015D, coast.z).normalize().scale(BASE_SPEED);
                    this.setDeltaMovement(drooped);
                }
                if (this.missedTicks >= MISSED_SELF_DESTRUCT_TICKS) {
                    this.selfDestructInAir(server);
                }
                return;
            }
        }

        // 4. Validate active radar datalink (never force-loads chunks).
        MachineRadarBlockEntity activeRadar = RadarGuidanceRegistry.getActiveRadar(server, this.guidingRadarPos);

        // 5. Acquire target if missing or dead (fall back to autonomous search if radar finds nothing).
        if (this.tracking == null || this.tracking.isRemoved() || !this.tracking.isAlive()) {
            this.minDistToTarget = Double.POSITIVE_INFINITY;
            this.prevDistToTarget = Double.POSITIVE_INFINITY;
            if (activeRadar != null) {
                this.tracking = RadarGuidanceRegistry.selectTargetForRadar(
                        server, activeRadar, this, this.getX(), this.getY(), this.getZ());
            }
            if (this.tracking == null) {
                this.tracking = this.findAutonomousTarget(server);
            }
        }

        // 6. Shockwave once on first target lock.
        if (!this.shockwaveSpawned && this.tracking != null && this.tracking.isAlive() && !this.tracking.isRemoved()) {
            this.shockwaveSpawned = true;
            ExplosionParticleUtils.spawnAirBombShockwave(server, this.getX(), this.getY(), this.getZ());
        }

        // 7. No target handling (altitude limit only applies when NO live target is tracked).
        if (this.tracking == null || this.tracking.isRemoved() || !this.tracking.isAlive()) {
            this.noTargetTicks++;
            double maxNoTargetAlt = Math.max(MAX_ALTITUDE_NO_TARGET, this.launchY + MAX_ALTITUDE_ABOVE_LAUNCH_NO_TARGET);
            if (this.noTargetTicks >= NO_TARGET_SELF_DESTRUCT_TICKS || this.getY() > maxNoTargetAlt) {
                this.selfDestructInAir(server);
            }
            return;
        }

        this.noTargetTicks = 0;
        this.aimAtTarget(server, activeRadar);
    }

    /**
     * Autonomous target search using {@link MissileTrackBroadcaster} (sees missiles
     * in unloaded chunks without a large AABB scan) within {@link #AUTONOMOUS_SEARCH_RADIUS}.
     */
    @Nullable
    protected MissileBaseEntity findAutonomousTarget(ServerLevel server) {
        Set<MissileBaseEntity> candidates = MissileTrackBroadcaster.getActiveMissiles(server);
        MissileBaseEntity closest = null;
        double bestDistSq = AUTONOMOUS_SEARCH_RADIUS * AUTONOMOUS_SEARCH_RADIUS;

        for (MissileBaseEntity e : candidates) {
            if (e == this || !e.isAlive() || e.isRemoved()) {
                continue;
            }
            if (e instanceof MissileAntiBallisticEntity || !e.canBeDetectedByRadar()) {
                continue;
            }
            double dx = e.getX() - this.getX();
            double dy = e.getY() - this.getY();
            double dz = e.getZ() - this.getZ();
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                closest = e;
            }
        }
        return closest;
    }

    @Nullable
    private MissileBaseEntity findOpportunisticForwardTarget(ServerLevel server) {
        Vec3 fwd = this.getDeltaMovement();
        if (fwd.lengthSqr() < 1.0E-8D) {
            return null;
        }
        fwd = fwd.normalize();
        double cosCone = Math.cos(SEEKER_HALF_ANGLE_RAD);
        double bestDistSq = AUTONOMOUS_SEARCH_RADIUS * AUTONOMOUS_SEARCH_RADIUS;
        MissileBaseEntity best = null;

        for (MissileBaseEntity e : MissileTrackBroadcaster.getActiveMissiles(server)) {
            if (e == this || !e.isAlive() || e.isRemoved()) {
                continue;
            }
            if (e instanceof MissileAntiBallisticEntity || !e.canBeDetectedByRadar()) {
                continue;
            }
            Vec3 to = new Vec3(e.getX() - this.getX(), e.getY() - this.getY(), e.getZ() - this.getZ());
            double distSq = to.lengthSqr();
            if (distSq > bestDistSq || distSq < 1.0E-6D) {
                continue;
            }
            double dot = fwd.dot(to.scale(1.0D / Math.sqrt(distSq)));
            if (dot >= cosCone) {
                bestDistSq = distSq;
                best = e;
            }
        }
        return best;
    }

    /**
     * Smooth G-limited steering toward a ballistically-predicted intercept point
     * with INS drift, periodic radar datalink resets, onboard terminal seeker damping,
     * continuous CPA proximity fuze, and overshoot detection.
     */
    protected void aimAtTarget(ServerLevel server, @Nullable MachineRadarBlockEntity activeRadar) {
        Entity tgt = this.tracking;
        Vec3 abmPrev = new Vec3(this.xOld, this.yOld, this.zOld);
        Vec3 abmCurr = this.position();
        Vec3 tgtPrev = new Vec3(tgt.xOld, tgt.yOld, tgt.zOld);
        Vec3 tgtCurr = tgt.position();

        // 1. Continuous CPA proximity fuze check (prevents high-speed head-on tunneling).
        double tStar = computeCpaFraction(abmPrev, abmCurr, tgtPrev, tgtCurr);
        Vec3 abmCpa = abmPrev.add(abmCurr.subtract(abmPrev).scale(tStar));
        Vec3 tgtCpa = tgtPrev.add(tgtCurr.subtract(tgtPrev).scale(tStar));
        double cpaDist = abmCpa.distanceTo(tgtCpa);

        if (cpaDist < PROXIMITY_KILL && this.activationTimer >= FUZE_ARM_TICKS) {
            this.setPos(abmCpa.x, abmCpa.y, abmCpa.z);
            this.detonateProximity(server);
            return;
        }

        Vec3 delta = tgtCurr.subtract(abmCurr);
        double dist = delta.length();
        Vec3 currentMotion = this.getDeltaMovement();
        Vec3 fwd = currentMotion.lengthSqr() > 1.0E-8D ? currentMotion.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        double angleToTarget = dist > 1.0E-6D ? angleBetween(fwd, delta.scale(1.0D / dist)) : 0.0D;

        // 2. Overshoot / gimbal loss detection after pitch-over and a close pass.
        if (this.activationTimer >= PITCH_OVER_END_TICK
                && this.minDistToTarget < OVERSHOOT_ARM_DIST
                && dist > this.prevDistToTarget + 1.5D
                && angleToTarget > OVERSHOOT_ANGLE_RAD) {
            this.hasPassedTarget = true;
            this.tracking = null;
            this.missedTicks = 0;
            return;
        }
        if (dist < this.minDistToTarget) {
            this.minDistToTarget = dist;
        }
        this.prevDistToTarget = dist;

        // 3. INS drift accumulation + radar datalink / terminal seeker correction.
        this.updateInsError(activeRadar, dist, angleToTarget);

        // 4. Two-iteration ballistic lead prediction.
        double abmSpeed = Math.max(BASE_SPEED * Math.max(this.velocity, 1.0D), BASE_SPEED);
        double leadTicks = Math.min(dist / abmSpeed, MAX_LEAD_TICKS);
        Vec3 predicted = this.predictTargetPosition(tgt, leadTicks);
        leadTicks = Math.min(abmCurr.distanceTo(predicted) / abmSpeed, MAX_LEAD_TICKS);
        predicted = this.predictTargetPosition(tgt, leadTicks);

        // Apply INS error and gentle mid-course loft.
        Vec3 aimPoint = predicted.add(this.insError);
        if (dist > 200.0D && aimPoint.y < this.getY() + 200.0D) {
            double loftFactor = Mth.clamp((dist - 200.0D) / 1000.0D, 0.0D, 1.0D);
            double loftY = Math.min(180.0D, dist * 0.14D * loftFactor);
            aimPoint = aimPoint.add(0.0D, loftY, 0.0D);
        }

        // 5. Compute desired direction with ground-clearance safety.
        Vec3 toAim = aimPoint.subtract(abmCurr);
        if (toAim.lengthSqr() <= 1.0E-8D) {
            toAim = delta;
        }
        if (toAim.lengthSqr() <= 1.0E-8D) {
            return;
        }
        Vec3 desiredDir = toAim.normalize();

        if (this.activationTimer < GROUND_SAFE_TICKS || (this.getY() - this.launchY) < GROUND_SAFE_ALTITUDE) {
            if (desiredDir.y < 0.15D) {
                desiredDir = new Vec3(desiredDir.x, 0.15D, desiredDir.z).normalize();
            }
        }

        // 6. Dynamic aerodynamic G-load turn-rate limit.
        double finCap = this.activationTimer < PITCH_OVER_END_TICK ? PITCH_OVER_TURN_RAD : MAX_FIN_TURN_RAD;
        double gCap = MAX_LAT_ACCEL / Math.max(abmSpeed, 1.0D);
        double maxTurnRad = Math.min(finCap, gCap);

        Vec3 newDir = rotateToward(fwd, desiredDir, maxTurnRad);
        this.setDeltaMovement(newDir.scale(BASE_SPEED));
    }

    private void updateInsError(@Nullable MachineRadarBlockEntity activeRadar, double dist, double angleToTarget) {
        if (this.insDriftVel == null) {
            double theta = this.random.nextDouble() * Math.PI * 2.0D;
            double z = this.random.nextDouble() * 2.0D - 1.0D;
            double r = Math.sqrt(Math.max(0.0D, 1.0D - z * z));
            double mag = INS_DRIFT_MIN + this.random.nextDouble() * (INS_DRIFT_MAX - INS_DRIFT_MIN);
            this.insDriftVel = new Vec3(r * Math.cos(theta) * mag, z * mag * 0.5D, r * Math.sin(theta) * mag);
        }

        // Slow random walk on gyroscope drift velocity.
        this.insDriftVel = this.insDriftVel.add(
                (this.random.nextDouble() - 0.5D) * 2.0D * INS_RANDOM_WALK,
                (this.random.nextDouble() - 0.5D) * INS_RANDOM_WALK,
                (this.random.nextDouble() - 0.5D) * 2.0D * INS_RANDOM_WALK);
        double driftCap = INS_DRIFT_MAX * 1.5D;
        double driftLen = this.insDriftVel.length();
        if (driftLen > driftCap) {
            this.insDriftVel = this.insDriftVel.scale(driftCap / driftLen);
        }

        this.insError = this.insError.add(this.insDriftVel);

        // Onboard terminal seeker damps remaining INS error when target is inside the gimbal cone.
        if (dist < TERMINAL_SEEKER_RANGE && angleToTarget <= SEEKER_HALF_ANGLE_RAD) {
            this.insError = this.insError.scale(INS_TERMINAL_DAMP);
            return;
        }

        // Periodic radar datalink correction clamps INS drift to radar resolution noise.
        if (activeRadar != null && (this.tickCount % RADAR_DATALINK_INTERVAL == 0)) {
            BlockPos rPos = activeRadar.getBlockPos();
            double radarDist = Math.sqrt(
                    Math.pow(this.getX() - (rPos.getX() + 0.5D), 2)
                            + Math.pow(this.getZ() - (rPos.getZ() + 0.5D), 2));
            double maxNoise = 1.0D + (radarDist / 1000.0D) * 1.8D;
            double errLen = this.insError.length();
            if (errLen > maxNoise) {
                this.insError = this.insError.scale(maxNoise / errLen);
            }
        }
    }

    private Vec3 predictTargetPosition(Entity tgt, double ticksAhead) {
        if (ticksAhead <= 0.0D) {
            return tgt.position();
        }
        if (tgt instanceof MissileBaseEntity missile && missile.getDecelY() > 0.0D && missile.hasPropulsion()) {
            double simTicks = Math.min(ticksAhead, MAX_LEAD_TICKS);
            double x = missile.getX();
            double y = missile.getY();
            double z = missile.getZ();
            Vec3 m = missile.getDeltaMovement();
            double mx = m.x;
            double my = m.y;
            double mz = m.z;
            double v = Math.max(missile.getMotionMultiplier(), 0.0D);
            double decelY = missile.getDecelY();
            double accelXZ = missile.getAccelXZ();

            double dx = missile.getImpactX() - missile.getStartX();
            double dz = missile.getImpactZ() - missile.getStartZ();
            double horizLen = Math.sqrt(dx * dx + dz * dz);
            double dirX = horizLen > 1.0E-6D ? (dx / horizLen) * accelXZ : 0.0D;
            double dirZ = horizLen > 1.0E-6D ? (dz / horizLen) * accelXZ : 0.0D;

            double dt = 2.0D;
            double elapsed = 0.0D;
            double floorY = Math.min(this.launchY, tgt.getY()) - 40.0D;
            while (elapsed < simTicks) {
                double step = Math.min(dt, simTicks - elapsed);
                double stepV = v * step;
                x += mx * stepV;
                y += my * stepV;
                z += mz * stepV;
                if (y < floorY) {
                    y = floorY;
                    break;
                }
                my -= decelY * stepV;
                if (my > 0.0D) {
                    mx += dirX * stepV;
                    mz += dirZ * stepV;
                } else if (my < 0.0D) {
                    mx -= dirX * stepV;
                    mz -= dirZ * stepV;
                }
                if (v < missile.maxVelocity()) {
                    v = Math.min(missile.maxVelocity(), v + 0.04D * step);
                }
                elapsed += step;
            }
            return new Vec3(x, y, z);
        }

        Vec3 tgtVel = new Vec3(tgt.getX() - tgt.xOld, tgt.getY() - tgt.yOld, tgt.getZ() - tgt.zOld);
        return tgt.position().add(tgtVel.scale(ticksAhead));
    }

    /**
     * Closest Point of Approach fraction {@code t in [0, 1]} between two linear segments
     * {@code [a0, a1]} and {@code [b0, b1]}.
     */
    public static double computeCpaFraction(Vec3 a0, Vec3 a1, Vec3 b0, Vec3 b1) {
        Vec3 p0 = a0.subtract(b0);
        Vec3 vRel = a1.subtract(a0).subtract(b1.subtract(b0));
        double denom = vRel.lengthSqr();
        if (denom <= 1.0E-10D) {
            return 1.0D;
        }
        return Mth.clamp(-p0.dot(vRel) / denom, 0.0D, 1.0D);
    }

    /** Angle in radians between two unit vectors. */
    public static double angleBetween(Vec3 a, Vec3 b) {
        return Math.acos(Mth.clamp(a.dot(b), -1.0D, 1.0D));
    }

    /**
     * Rotates unit vector {@code from} toward unit vector {@code to} by at most
     * {@code maxAngleRad} radians, safely handling parallel and anti-parallel cases.
     */
    public static Vec3 rotateToward(Vec3 from, Vec3 to, double maxAngleRad) {
        double dot = Mth.clamp(from.dot(to), -1.0D, 1.0D);
        if (dot > 0.999999D) {
            return to;
        }
        double angle = Math.acos(dot);
        if (angle <= maxAngleRad) {
            return to;
        }
        double t = maxAngleRad / angle;
        if (dot < -0.999999D) {
            // Anti-parallel: pick any deterministic orthogonal axis for Rodrigues rotation.
            Vec3 fallback = Math.abs(from.y) < 0.9D ? new Vec3(0.0D, 1.0D, 0.0D) : new Vec3(1.0D, 0.0D, 0.0D);
            Vec3 axis = from.cross(fallback).normalize();
            return from.scale(Math.cos(maxAngleRad)).add(axis.scale(Math.sin(maxAngleRad))).normalize();
        }
        // Spherical linear interpolation (slerp).
        double sinAngle = Math.sin(angle);
        double wFrom = Math.sin((1.0D - t) * angle) / sinAngle;
        double wTo = Math.sin(t * angle) / sinAngle;
        return from.scale(wFrom).add(to.scale(wTo)).normalize();
    }

    protected void detonateProximity(ServerLevel server) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();

        server.explode(this, x, y, z, PROXIMITY_BLAST, Level.ExplosionInteraction.BLOCK);

        // Guarantee air-burst kill against tracked/nearby enemy missiles regardless of explosion exposure.
        double killRadiusSq = (PROXIMITY_KILL + PROXIMITY_KILL_PADDING) * (PROXIMITY_KILL + PROXIMITY_KILL_PADDING);
        for (MissileBaseEntity m : MissileTrackBroadcaster.getActiveMissiles(server)) {
            if (m == this || !m.isAlive() || m.isRemoved() || m instanceof MissileAntiBallisticEntity) {
                continue;
            }
            if (m.distanceToSqr(x, y, z) <= killRadiusSq) {
                m.hurt(server.damageSources().explosion(this, this), 100.0F);
            }
        }
        if (this.tracking != null && this.tracking.isAlive() && !this.tracking.isRemoved()
                && this.tracking.distanceToSqr(x, y, z) <= killRadiusSq) {
            this.tracking.hurt(server.damageSources().explosion(this, this), 100.0F);
        }

        ExplosionParticleUtils.spawnAirBombSparks(server, x, y, z);
        if (server.getServer() != null) {
            int tick = server.getServer().getTickCount();
            server.getServer().tell(new net.minecraft.server.TickTask(tick + 2, () ->
                    ExplosionParticleUtils.spawnAirBombShockwave(server, x, y, z)));
            server.getServer().tell(new net.minecraft.server.TickTask(tick + 5, () ->
                    ExplosionParticleUtils.spawnAirBombMushroomCloud(server, x, y, z)));
        }

        MissileWarheadEffects.missileDestroyed(server, this,
                x, y, z, this.getDeltaMovement(),
                MissileWarheadEffects.defaultDebrisForTier(0), ItemStack.EMPTY);

        releaseChunkTicket();
        this.discard();
    }

    /** Clean mid-air self-destruct without terrain damage. */
    protected void selfDestructInAir(ServerLevel server) {
        double x = this.getX();
        double y = this.getY();
        double z = this.getZ();
        ExplosionParticleUtils.spawnAirBombSparks(server, x, y, z);
        ExplosionParticleUtils.spawnAirBombShockwave(server, x, y, z);
        releaseChunkTicket();
        this.discard();
    }

    @Override
    protected void onMissileImpact(BlockPos pos) {
        if (this.level().isClientSide) {
            return;
        }
        if (this.activationTimer >= FUZE_ARM_TICKS && this.level() instanceof ServerLevel server) {
            server.explode(this,
                    pos.getX() + 0.5D,
                    pos.getY() + 0.5D,
                    pos.getZ() + 0.5D,
                    IMPACT_BLAST, Level.ExplosionInteraction.BLOCK);
        }
    }

    @Override
    protected void updateRotationFromMotion() {
        if (this.activationTimer < CLEARANCE_TICKS) {
            this.setXRot(0.0F);
            return;
        }

        Vec3 motion = this.getDeltaMovement();
        if (motion.lengthSqr() < 0.001D) {
            return;
        }

        double f2 = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        this.setXRot((float) (Math.atan2(motion.y, f2) * 180.0D / Math.PI) - 90.0F);
        if (f2 > 1.0E-5D) {
            this.setYRot((float) (Math.atan2(motion.x, motion.z) * 180.0D / Math.PI));
        }
    }

    @Override
    protected boolean needsAutoLaunch() {
        return false;
    }

    @Override
    public void initLaunch(double x, double y, double z, int targetX, int targetZ) {
        this.setPos(x, y, z);
        this.startX = (int) x;
        this.startZ = (int) z;
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.launchY = y;
        this.setDeltaMovement(0.0D, BASE_SPEED, 0.0D);
        this.setYRot(0.0F);
        this.setXRot(0.0F);
        this.xRotO = 0.0F;
        this.yRotO = 0.0F;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ABMActivation", this.activationTimer);
        tag.putDouble("ABMLaunchY", this.launchY);
        tag.putInt("ABMNoTargetTicks", this.noTargetTicks);
        tag.putInt("ABMMissedTicks", this.missedTicks);
        tag.putBoolean("ABMHasPassedTarget", this.hasPassedTarget);
        tag.putBoolean("ABMShockwaveSpawned", this.shockwaveSpawned);
        tag.putDouble("ABMInsErrX", this.insError.x);
        tag.putDouble("ABMInsErrY", this.insError.y);
        tag.putDouble("ABMInsErrZ", this.insError.z);
        if (this.guidingRadarPos != null) {
            tag.putInt("ABMRadarX", this.guidingRadarPos.getX());
            tag.putInt("ABMRadarY", this.guidingRadarPos.getY());
            tag.putInt("ABMRadarZ", this.guidingRadarPos.getZ());
        }
        if (this.tracking != null) {
            tag.putUUID("ABMTrackingUUID", this.tracking.getUUID());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.activationTimer = tag.getInt("ABMActivation");
        this.launchY = tag.contains("ABMLaunchY") ? tag.getDouble("ABMLaunchY") : this.getY();
        this.noTargetTicks = tag.getInt("ABMNoTargetTicks");
        this.missedTicks = tag.getInt("ABMMissedTicks");
        this.hasPassedTarget = tag.getBoolean("ABMHasPassedTarget");
        this.shockwaveSpawned = tag.getBoolean("ABMShockwaveSpawned");
        if (tag.contains("ABMInsErrX")) {
            this.insError = new Vec3(
                    tag.getDouble("ABMInsErrX"),
                    tag.getDouble("ABMInsErrY"),
                    tag.getDouble("ABMInsErrZ"));
        }
        if (tag.contains("ABMRadarX")) {
            this.guidingRadarPos = new BlockPos(
                    tag.getInt("ABMRadarX"),
                    tag.getInt("ABMRadarY"),
                    tag.getInt("ABMRadarZ"));
        }
        if (tag.hasUUID("ABMTrackingUUID") && this.level() instanceof ServerLevel server) {
            Entity e = server.getEntity(tag.getUUID("ABMTrackingUUID"));
            if (e instanceof MissileBaseEntity) {
                this.tracking = e;
            }
        }
    }

    @Override
    public IRadarDetectable.RadarTargetType getTargetType() {
        return IRadarDetectable.RadarTargetType.MISSILE_AB;
    }
}

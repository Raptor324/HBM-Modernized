package com.hbm_m.entity.vehicle;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Gemeinsames der Fluggeraete: Querneigung, Triebwerksleistung, Fahrwerk, Aufprallschaden und Absturz.
 *
 * <p>Wird ein Fluggeraet in der Luft zerstoert, stuerzt es brennend ab und explodiert erst am Boden.
 */
public abstract class AircraftEntity extends VehicleEntity {

    private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(AircraftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> POWER = SynchedEntityData.defineId(AircraftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(AircraftEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> CRASHING = SynchedEntityData.defineId(AircraftEntity.class, EntityDataSerializers.BOOLEAN);

    private static final double CRASH_IMPACT = 0.5D;
    private static final double IMPACT_DAMAGE = 45.0D;

    private float lastRoll;
    private float crashSpin;

    protected AircraftEntity(EntityType<? extends AircraftEntity> type, Level level) {
        super(type, level);
    }

    /** Hoehe der Drehachse ueber dem Boden, um sie neigt sich das Fluggeraet. */
    public abstract double rotationCenter();

    protected abstract void fly(ServerLevel server);

    @Override
    public Fluid fuelType() { return ModFluids.KEROSENE.getSource(); }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(ROLL, 0.0F);
        this.entityData.define(POWER, 0.0F);
        this.entityData.define(SPEED, 0.0F);
        this.entityData.define(CRASHING, false);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLL, 0.0F);
        builder.define(POWER, 0.0F);
        builder.define(SPEED, 0.0F);
        builder.define(CRASHING, false);
    }
    *///?}

    public float getRoll() { return this.entityData.get(ROLL); }
    public float getRoll(float partialTick) { return Mth.lerp(partialTick, this.lastRoll, getRoll()); }
    /** Rotordrehzahl oder Schubhebel, 0 bis 1. */
    public float getPower() { return this.entityData.get(POWER); }
    /** Fahrt in Bloecken pro Tick. */
    public float getAirSpeed() { return this.entityData.get(SPEED); }
    public boolean isCrashing() { return this.entityData.get(CRASHING); }

    protected void setRoll(float roll) { this.entityData.set(ROLL, roll); }
    protected void setPower(float power) { this.entityData.set(POWER, Mth.clamp(power, 0.0F, 1.0F)); }

    @Override
    public float engineLoad() { return getPower(); }

    @Override
    public boolean isEngineRunning() { return getPower() > 0.05F; }

    @Override
    protected boolean mayBoard() { return !isCrashing(); }

    @Override
    public float cameraDistance() { return 14.0F; }

    @Override
    public String speedLine() {
        return Math.round(getAirSpeed() * 72.0F) + " KM/H  ALT " + Math.round(heightAboveGround()) + " M";
    }

    /** Anders als am Boden zaehlen hier auch Querlage und steile Winkel. Gleiche Reihenfolge wie im Renderer. */
    @Override
    public Vec3 onBody(double left, double up, double forward) {
        double roll = Math.toRadians(getRoll());
        double pitch = Math.toRadians(getXRot());
        double yaw = Math.toRadians(getYRot());
        double height = up - rotationCenter();
        double x = left * Math.cos(roll) - height * Math.sin(roll);
        double y = left * Math.sin(roll) + height * Math.cos(roll);
        double tilted = y * Math.cos(pitch) - forward * Math.sin(pitch);
        double z = y * Math.sin(pitch) + forward * Math.cos(pitch);
        return new Vec3(getX() + x * Math.cos(yaw) - z * Math.sin(yaw),
                getY() + rotationCenter() + tilted,
                getZ() + x * Math.sin(yaw) + z * Math.cos(yaw));
    }

    protected Vec3 nose() { return Vec3.directionFromRotation(getXRot(), getYRot()); }

    protected double heightAboveGround() {
        return getY() - level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(getX()), Mth.floor(getZ()));
    }

    // -- Takt ---------------------------------------------------------------------

    @Override
    protected void serverTick(ServerLevel server) {
        if (isCrashing()) {
            crash(server);
        } else {
            fly(server);
        }
        this.entityData.set(SPEED, (float) getDeltaMovement().length());
    }

    /** Bewegt das Fluggeraet und rechnet harte Beruehrungen als Schaden an. */
    protected void moveThrough(ServerLevel server, Vec3 velocity) {
        Vec3 from = position();
        move(MoverType.SELF, velocity);
        Vec3 moved = position().subtract(from);
        double impact = velocity.subtract(moved).length();
        setDeltaMovement(moved);
        if (impact > CRASH_IMPACT) {
            hurt(server.damageSources().flyIntoWall(), (float) (impact * IMPACT_DAMAGE));
        }
    }

    @Override
    protected void clientTick() {
        this.lastRoll = getRoll();
        float health = getHealthFraction();
        if (health < 0.5F) {
            Vec3 at = onBody(0.0D, rotationCenter() + 0.8D, -1.5D);
            level().addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0.0D, 0.08D, 0.0D);
            if (health < 0.25F) {
                level().addParticle(ParticleTypes.FLAME, at.x, at.y, at.z, 0.0D, 0.04D, 0.0D);
            }
        }
    }

    // -- Absturz --------------------------------------------------------------------

    @Override
    protected void onDestroyed(ServerLevel server) {
        if (onGround() || heightAboveGround() < 2.0D) {
            blowUp(server, 12.0F);
        } else if (!isCrashing()) {
            this.entityData.set(CRASHING, true);
            playSound(server, position(), "hbm:entity.planeShotDown", 12.0F, 1.0F);
        }
    }

    private void crash(ServerLevel server) {
        setPower(Math.max(0.15F, getPower() - 0.004F));
        this.crashSpin = Math.min(9.0F, this.crashSpin + 0.2F);
        setYRot(getYRot() + this.crashSpin);
        setXRot(Mth.approach(getXRot(), 28.0F, 0.5F));
        setRoll(Mth.approach(getRoll(), 30.0F, 0.6F));
        Vec3 motion = getDeltaMovement();
        Vec3 next = new Vec3(motion.x * 0.99D, Math.max(-1.5D, motion.y - 0.04D), motion.z * 0.99D);
        move(MoverType.SELF, next);
        setDeltaMovement(next);
        Vec3 fire = onBody(0.0D, rotationCenter(), -1.0D);
        server.sendParticles(ParticleTypes.LARGE_SMOKE, fire.x, fire.y, fire.z, 6, 0.8D, 0.5D, 0.8D, 0.02D);
        server.sendParticles(ParticleTypes.FLAME, fire.x, fire.y, fire.z, 8, 0.8D, 0.5D, 0.8D, 0.02D);
        if (onGround() || this.horizontalCollision || getY() < level().getMinBuildHeight()) {
            playSound(server, position(), "hbm:entity.planeCrash", 25.0F, 1.0F);
            blowUp(server, 15.0F);
        }
    }

    /** Neben dem Cockpit absetzen, am Boden auf festem Grund. */
    @Override
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity passenger) {
        Vec3 seat = seat();
        Vec3 beside = onBody(getType().getWidth() * 0.5D + 1.2D, 0.2D, seat.z);
        return onGround() ? new Vec3(beside.x, getY() + 0.1D, beside.z) : beside;
    }
}

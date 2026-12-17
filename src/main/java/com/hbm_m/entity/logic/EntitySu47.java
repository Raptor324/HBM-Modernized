package com.hbm_m.entity.logic;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.missile.MissileAmraamEntity;
import com.hbm_m.entity.vehicle.AirPicture;
import com.hbm_m.entity.vehicle.AircraftEntity;
import com.hbm_m.entity.vehicle.Gunnery;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.weapon.sedna.factory.XFactoryTurret;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Su-47 Berkut: Kampfjet mit nach vorn gepfeilten Tragflaechen.
 *
 * <p><b>Fliegen.</b> W/S stellen den Schub, Springen zuendet den Nachbrenner, Sprinten faehrt die Luftbremse aus. In der
 * Luft folgt die Nase dem Blick und das Flugzeug legt sich dafuer in die Kurve. Am Boden lenken A/D das Bugrad. Er hebt
 * ab, sobald er bei {@link #TAKEOFF_SPEED} die Nase hebt, und sackt durch, wenn er langsamer als
 * {@link #STALL_SPEED} wird. Das Fahrwerk faehrt selbst ein und aus.
 *
 * <p><b>Waffen.</b> 30-mm-Kanone starr nach vorn. Die Lenkwaffen brauchen ein Ziel, das das Bordradar vor der Nase
 * erfasst hat.
 */
public class EntitySu47 extends AircraftEntity {

    private static final EntityDataAccessor<Float> GEAR = SynchedEntityData.defineId(EntitySu47.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> AFTERBURNER = SynchedEntityData.defineId(EntitySu47.class, EntityDataSerializers.BOOLEAN);
    /** Entfernung des erfassten Ziels in Bloecken, 0 = keins. */
    private static final EntityDataAccessor<Integer> LOCK = SynchedEntityData.defineId(EntitySu47.class, EntityDataSerializers.INT);

    private static final byte EVENT_GUN = 60;
    private static final byte EVENT_MISSILE = 61;

    private static final double[] PART_OFFSETS = {-7.4D, -3.8D, 3.8D, 7.0D};
    private static final Vec3 SEAT = new Vec3(0.0D, 1.9D, 4.6D);
    private static final Vec3 GUN = new Vec3(-0.95D, 2.9D, 4.2D);
    private static final Vec3 EXHAUST = new Vec3(0.75D, 2.3D, -9.9D);

    private static final double TAKEOFF_SPEED = 0.95D;
    private static final double STALL_SPEED = 0.85D;
    private static final float THROTTLE_RATE = 0.02F;
    private static final double THRUST = 0.035D;
    private static final double AFTERBURNER_THRUST = 0.032D;
    private static final double DRAG = 0.0075D;
    private static final double AIRBRAKE = 0.02D;
    private static final double GEAR_DRAG = 0.004D;
    private static final double GRAVITY_ALONG_NOSE = 0.03D;
    private static final double MAX_SINK = 1.0D;
    private static final double WHEEL_BRAKE = 0.02D;
    private static final double ROLLING_DRAG = 0.0015D;
    private static final float PITCH_RATE = 2.6F;
    private static final float TURN_RATE = 2.8F;
    private static final float MAX_BANK = 75.0F;
    private static final float BANK_RATE = 5.0F;
    private static final float ROTATION_PITCH = -12.0F;
    private static final float GEAR_RATE = 0.02F;
    private static final double GEAR_UP_HEIGHT = 12.0D;
    private static final double GEAR_DOWN_HEIGHT = 30.0D;
    private static final double GEAR_DOWN_SPEED = 1.5D;

    private static final double FUEL_IDLE = 0.15D;
    private static final double FUEL_FULL = 1.0D;
    private static final double FUEL_AFTERBURNER = 1.6D;

    private static final double LOCK_RANGE = 3_000.0D;
    private static final double LOCK_CONE = Math.cos(Math.toRadians(25.0D));
    private static final int SCAN_INTERVAL = 5;
    private static final float GUN_DAMAGE = 12.0F;
    private static final int MISSILE_INTERVAL = 30;

    private double airSpeed;
    private double sink;
    private int gunCooldown;
    private int missileCooldown;
    @Nullable
    private Entity target;

    public EntitySu47(EntityType<? extends EntitySu47> type, Level level) {
        super(type, level);
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(GEAR, 0.0F);
        this.entityData.define(AFTERBURNER, false);
        this.entityData.define(LOCK, 0);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GEAR, 0.0F);
        builder.define(AFTERBURNER, false);
        builder.define(LOCK, 0);
    }
    *///?}

    @Override
    protected List<Weapon> createWeapons() {
        return List.of(new Weapon("GSH-30-1", List.of(ModItems.AMMO_DGK.get()), 100, 2),
                new Weapon("AIM-120", List.of(ModItems.MISSILE_AMRAAM.get()), 1, 6));
    }

    @Override public float maxHealth() { return 160.0F; }
    @Override public int fuelCapacity() { return 20_000; }
    @Override public double rotationCenter() { return 2.4D; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partWidth() { return 2.6F; }
    @Override protected float partHeight() { return 3.2F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected String controlsKey() { return "entity.hbm_m.su47.controls"; }
    @Override public String engineSound() { return "hbm:block.turbinegasRunning"; }
    @Override public float cameraDistance() { return 18.0F; }
    @Override public float engineLoad() { return isAfterburning() ? 1.0F : getPower() * 0.75F; }
    @Override public boolean isEngineRunning() { return hasFuel() && (isVehicle() || getPower() > 0.05F); }

    @Override
    public String statusLine() {
        int lock = this.entityData.get(LOCK);
        return "THR " + Math.round(getPower() * 100.0F) + "%" + (isAfterburning() ? " AB" : "")
                + (getGearRetraction() < 0.5F ? "  GEAR" : "") + (lock > 0 ? "  LOCK " + lock + " M" : "");
    }

    /** 0 = ausgefahren, 1 = eingezogen. */
    public float getGearRetraction() { return this.entityData.get(GEAR); }
    public boolean isAfterburning() { return this.entityData.get(AFTERBURNER); }

    // -- Flug ------------------------------------------------------------------------

    @Override
    protected void fly(ServerLevel server) {
        this.gunCooldown = Math.max(0, this.gunCooldown - 1);
        this.missileCooldown = Math.max(0, this.missileCooldown - 1);
        Player pilot = getDriver();
        HbmPlayerProps keys = pilot != null ? HbmPlayerProps.get(pilot) : null;
        boolean grounded = onGround();

        double throttle = keys == null ? -1.0D : axis(keys, EnumKeybind.HELI_FORWARD, EnumKeybind.HELI_BACK);
        double steering = keys == null ? 0.0D : axis(keys, EnumKeybind.HELI_LEFT, EnumKeybind.HELI_RIGHT);
        setPower(hasFuel() ? getPower() + (float) throttle * THROTTLE_RATE : 0.0F);
        boolean burner = keys != null && hasFuel() && getPower() > 0.9F && keys.getKeyPressed(EnumKeybind.HELI_UP);
        boolean brake = keys == null ? grounded : keys.getKeyPressed(EnumKeybind.HELI_DOWN);
        this.entityData.set(AFTERBURNER, burner);
        if (pilot != null || getPower() > 0.0F) {
            burn(FUEL_IDLE + getPower() * (FUEL_FULL - FUEL_IDLE) + (burner ? FUEL_AFTERBURNER : 0.0D));
        }

        double acceleration = getPower() * THRUST + (burner ? AFTERBURNER_THRUST : 0.0D) - DRAG * this.airSpeed * this.airSpeed
                + Math.sin(Math.toRadians(getXRot())) * GRAVITY_ALONG_NOSE
                - (brake ? AIRBRAKE : 0.0D) - (getGearRetraction() < 1.0F && !grounded ? GEAR_DRAG : 0.0D);
        if (grounded) {
            boolean stopping = brake || throttle < 0.0D && getPower() <= 0.0F;
            acceleration -= ROLLING_DRAG + (stopping ? WHEEL_BRAKE : 0.0D);
        }
        this.airSpeed = Math.max(0.0D, this.airSpeed + acceleration);

        float wantedPitch = pilot != null ? Mth.clamp(pilot.getXRot(), -80.0F, 80.0F) : 6.0F;
        boolean rolling = grounded && !(this.airSpeed > TAKEOFF_SPEED && wantedPitch < -4.0F);
        if (rolling) {
            taxi(steering);
        } else {
            steer(pilot, wantedPitch, grounded);
        }
        moveThrough(server, nose().scale(this.airSpeed).add(0.0D, rolling ? -0.08D : -this.sink, 0.0D));
        if (isRemoved()) {
            return;
        }
        if (this.horizontalCollision) {
            this.airSpeed = Math.min(this.airSpeed, getDeltaMovement().horizontalDistance());
        }
        if (onGround() && getGearRetraction() > 0.5F && this.airSpeed > 0.1D) {
            // Bauchlandung
            this.airSpeed *= 0.95D;
            hurt(server.damageSources().flyIntoWall(), 4.0F);
        }
        moveGear();
        fight(server, pilot, keys);
    }

    /** Am Boden: Bugradlenkung, Nase waagrecht. */
    private void taxi(double steering) {
        this.sink = 0.0D;
        float rate = (float) (2.2D * Math.min(1.0D, this.airSpeed * 5.0D) / (1.0D + this.airSpeed * 2.0D));
        setYRot(getYRot() - (float) steering * rate);
        setXRot(Mth.approach(getXRot(), 0.0F, 2.0F));
        setRoll(Mth.approach(getRoll(), 0.0F, BANK_RATE));
    }

    /** In der Luft: die Nase folgt dem Blick, die Querlage dreht mit. Ohne Fahrt greifen die Ruder nicht. */
    private void steer(@Nullable Player pilot, float wantedPitch, boolean leaving) {
        double ratio = this.airSpeed / STALL_SPEED;
        float lift = (float) Math.min(1.0D, ratio * ratio);
        float pitchGoal = leaving ? Math.max(wantedPitch, ROTATION_PITCH) : wantedPitch;
        float error = pilot == null ? 0.0F : Mth.degreesDifference(getYRot(), pilot.getYRot());
        float bank = leaving ? 0.0F : Mth.clamp(error * 1.8F, -MAX_BANK, MAX_BANK);
        setRoll(Mth.approach(getRoll(), bank, BANK_RATE * lift));
        float turn = Mth.sin((float) Math.toRadians(getRoll())) * TURN_RATE + Mth.clamp(error * 0.06F, -0.5F, 0.5F);
        if (Math.abs(turn) > Math.abs(error)) {
            turn = error;
        }
        setYRot(getYRot() + turn * lift);
        float pitch = Mth.approach(getXRot(), pitchGoal, PITCH_RATE * lift);
        // Abgerissene Stroemung: die Nase faellt, bis wieder Fahrt da ist.
        setXRot(lift < 1.0F ? Mth.approach(pitch, 35.0F, (1.0F - lift) * 2.5F) : pitch);
        this.sink += ((1.0D - lift) * MAX_SINK - this.sink) * 0.08D;
    }

    private void moveGear() {
        double height = heightAboveGround();
        boolean down = onGround() || height < GEAR_UP_HEIGHT || height < GEAR_DOWN_HEIGHT && this.airSpeed < GEAR_DOWN_SPEED;
        this.entityData.set(GEAR, Mth.approach(getGearRetraction(), down ? 0.0F : 1.0F, GEAR_RATE));
    }

    // -- Waffen ------------------------------------------------------------------------

    private void fight(ServerLevel server, @Nullable Player pilot, @Nullable HbmPlayerProps keys) {
        if (pilot == null || keys == null || onGround()) {
            this.target = null;
            this.entityData.set(LOCK, 0);
            return;
        }
        if (this.tickCount % SCAN_INTERVAL == 0) {
            this.target = findTarget(server);
            this.entityData.set(LOCK, this.target == null ? 0 : Math.max(1, (int) this.target.distanceTo(this)));
        }
        if (keys.getKeyPressed(EnumKeybind.GUN_PRIMARY) && this.gunCooldown <= 0 && takeRound(0) != null) {
            this.gunCooldown = 1;
            Vec3 muzzle = onBody(GUN.x, GUN.y, GUN.z);
            Gunnery.fire(server, this, pilot, XFactoryTurret.dgk_normal, GUN_DAMAGE, 0.005F, muzzle, nose());
            server.broadcastEntityEvent(this, EVENT_GUN);
            playSound(server, muzzle, "hbm:turret.howard_fire", 4.0F, 1.2F + this.random.nextFloat() * 0.1F);
        }
        if (keys.getKeyPressed(EnumKeybind.GUN_SECONDARY) && this.missileCooldown <= 0 && this.target != null
                && !this.target.isRemoved() && takeRound(1) != null) {
            this.missileCooldown = MISSILE_INTERVAL;
            Vec3 rail = onBody(0.0D, 0.6D, 1.0D);
            MissileAmraamEntity missile = new MissileAmraamEntity(ModEntities.MISSILE_AMRAAM.get(), server);
            missile.launch(rail, nose(), this.target);
            missile.setLauncherOwner(pilot.getUUID());
            missile.setLaunchFacing(getDirection());
            server.addFreshEntity(missile);
            server.broadcastEntityEvent(this, EVENT_MISSILE);
            playSound(server, rail, "hbm:turret.richard_fire", 5.0F, 0.8F);
        }
    }

    @Nullable
    private Entity findTarget(ServerLevel server) {
        Vec3 nose = nose();
        Entity best = null;
        double bestSq = Double.MAX_VALUE;
        // Das Bordradar schaut auch nach unten, darum liegt der Beobachtungspunkt unter der Welt.
        Vec3 origin = new Vec3(getX(), level().getMinBuildHeight(), getZ());
        for (Entity contact : AirPicture.contacts(server, this, origin, LOCK_RANGE)) {
            Vec3 path = contact.position().subtract(position());
            double distSq = path.lengthSqr();
            if (distSq < bestSq && path.normalize().dot(nose) > LOCK_CONE) {
                bestSq = distSq;
                best = contact;
            }
        }
        return best;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_GUN) {
            Gunnery.flash(level(), onBody(GUN.x, GUN.y, GUN.z), nose(), getDeltaMovement(), 4, 0.8D);
        } else if (id == EVENT_MISSILE) {
            Gunnery.backblast(level(), onBody(0.0D, 0.8D, -2.0D), nose().scale(-1.0D), 14);
        } else {
            super.handleEntityEvent(id);
        }
    }

    // -- Anzeige --------------------------------------------------------------------------

    @Override
    protected void clientTick() {
        super.clientTick();
        if (getPower() < 0.1F) {
            return;
        }
        Vec3 back = nose().scale(-1.0D);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 at = onBody(side * EXHAUST.x, EXHAUST.y, EXHAUST.z);
            if (isAfterburning()) {
                for (int i = 0; i < 4; i++) {
                    double speed = 0.3D + i * 0.15D;
                    level().addParticle(ParticleTypes.FLAME, at.x, at.y, at.z, back.x * speed, back.y * speed, back.z * speed);
                }
            } else if (this.tickCount % 2 == 0) {
                level().addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, back.x * 0.2D, back.y * 0.2D, back.z * 0.2D);
            }
        }
    }
}

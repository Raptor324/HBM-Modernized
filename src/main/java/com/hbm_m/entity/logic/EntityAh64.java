package com.hbm_m.entity.logic;

import java.util.List;

import com.hbm_m.entity.vehicle.AircraftEntity;
import com.hbm_m.entity.vehicle.Gunnery;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.hbm_m.item.weapon.sedna.WeaponItems;
import com.hbm_m.item.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm_m.item.weapon.sedna.factory.XFactoryRocket;
import com.hbm_m.item.weapon.sedna.factory.XFactoryTurret;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * AH-64 Apache: Kampfhubschrauber mit 30-mm-Kanone M230 unter dem Bug und ungelenkten 70-mm-Raketen.
 *
 * <p>Flugmechanik wie beim Ka-52: Neigung erzeugt Vortrieb, die Nase folgt dem Blick, Springen steigt, Sprinten sinkt.
 * Anders als dort schwenkt die Kanone weit nach beiden Seiten. Ohne Treibstoff sinkt er in Autorotation zu Boden.
 */
public class EntityAh64 extends AircraftEntity {

    /** Lage der Drehpunkte im Fahrzeugraum, aus dem Modell gemessen. Die Rotorachse liegt im Ursprung. */
    public static final double ROTOR_Y = 4.2D;
    public static final double TAIL_ROTOR_Y = 3.87D;
    public static final double TAIL_ROTOR_Z = -9.15D;
    public static final double GUN_Y = 0.95D;
    public static final double GUN_Z = 2.5D;
    /** Das Rohr zeigt im Modell leicht nach oben. */
    public static final float GUN_REST_PITCH = -16.0F;

    private static final EntityDataAccessor<Float> GUN_YAW = SynchedEntityData.defineId(EntityAh64.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GUN_PITCH = SynchedEntityData.defineId(EntityAh64.class, EntityDataSerializers.FLOAT);

    private static final byte EVENT_GUN = 60;
    private static final byte EVENT_ROCKET_LEFT = 61;
    private static final byte EVENT_ROCKET_RIGHT = 62;

    private static final double[] PART_OFFSETS = {-7.6D, -4.4D, 3.2D};
    private static final Vec3 SEAT = new Vec3(0.0D, 1.35D, 1.5D);

    private static final float SPOOL = 0.02F;
    private static final float MAX_TILT_FORWARD = 26.0F;
    private static final float MAX_TILT_BACK = 16.0F;
    private static final float MAX_BANK = 32.0F;
    private static final float TILT_RATE = 3.0F;
    private static final float BANK_RATE = 4.0F;
    private static final double TILT_THRUST = 0.13D;
    private static final double DRAG_LINEAR = 0.01D;
    private static final double DRAG_QUADRATIC = 0.006D;
    private static final double HOVER_BRAKE = 0.05D;
    private static final double CLIMB_RATE = 0.6D;
    private static final double SINK_RATE = 0.7D;
    private static final double AUTOROTATION = 0.3D;
    /** Kurz ueber dem Boden faengt der Pilot ab, sonst waere jede Landung ein Schaden. */
    private static final double FLARE_HEIGHT = 5.0D;
    private static final double FLARE_RATE = 0.25D;
    private static final double VERTICAL_RESPONSE = 0.16D;
    private static final double TILT_LIFT_LOSS = 0.35D;
    private static final float MAX_YAW_RATE = 6.0F;
    private static final double FUEL_IDLE = 0.2D;
    private static final double FUEL_FULL = 0.9D;

    private static final double AIM_RANGE = 256.0D;
    private static final float GUN_YAW_LIMIT = 86.0F;
    private static final float GUN_UP = -11.0F;
    private static final float GUN_DOWN = 60.0F;
    private static final float GUN_SLEW = 6.0F;
    private static final double GUN_LENGTH = 1.7D;
    private static final int GUN_INTERVAL = 2;
    private static final float GUN_DAMAGE = 10.0F;
    private static final int ROCKET_INTERVAL = 6;
    private static final float ROCKET_DAMAGE = 25.0F;
    private static final Vec3 POD = new Vec3(2.75D, 1.1D, 1.0D);

    private float yawRate;
    private int gunCooldown;
    private int rocketCooldown;
    private boolean rocketSide;

    private float rotorAngle;
    private float lastRotorAngle;

    public EntityAh64(EntityType<? extends EntityAh64> type, Level level) {
        super(type, level);
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(GUN_YAW, 0.0F);
        this.entityData.define(GUN_PITCH, 0.0F);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GUN_YAW, 0.0F);
        builder.define(GUN_PITCH, 0.0F);
    }
    *///?}

    @Override
    protected List<Weapon> createWeapons() {
        return List.of(
                new Weapon("M230 30 MM", List.of(ModItems.AMMO_DGK.get()), 100, 3),
                new Weapon("HYDRA 70", List.of(WeaponItems.ammo(EnumAmmo.ROCKET_HE), WeaponItems.ammo(EnumAmmo.ROCKET_HEAT),
                        WeaponItems.ammo(EnumAmmo.ROCKET_DEMO), WeaponItems.ammo(EnumAmmo.ROCKET_INC),
                        WeaponItems.ammo(EnumAmmo.ROCKET_PHOSPHORUS)), 1, 4));
    }

    @Override public float maxHealth() { return 200.0F; }
    @Override public int fuelCapacity() { return 12_000; }
    @Override public double rotationCenter() { return 2.0D; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partWidth() { return 2.0F; }
    @Override protected float partHeight() { return 2.6F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected String controlsKey() { return "entity.hbm_m.ah64.controls"; }
    @Override public String engineSound() { return "hbm:entity.chopperFlyingLoop"; }

    /** Kanonenwinkel gegen den Rumpf, im Uhrzeigersinn. */
    public float getGunYaw() { return this.entityData.get(GUN_YAW); }
    /** Kanonenwinkel gegen den Horizont, nach unten positiv. */
    public float getGunPitch() { return this.entityData.get(GUN_PITCH); }
    public float getRotorAngle(float partialTick) { return Mth.lerp(partialTick, this.lastRotorAngle, this.rotorAngle); }

    // -- Flug ----------------------------------------------------------------------

    @Override
    protected void fly(ServerLevel server) {
        this.gunCooldown = Math.max(0, this.gunCooldown - 1);
        this.rocketCooldown = Math.max(0, this.rocketCooldown - 1);
        Player pilot = getDriver();
        HbmPlayerProps keys = pilot != null ? HbmPlayerProps.get(pilot) : null;
        boolean grounded = onGround();
        // Steigt der Pilot in der Luft aus, landet der Hubschrauber von selbst.
        boolean engine = hasFuel() && (pilot != null || !grounded);
        setPower(getPower() + (engine ? SPOOL : grounded ? -0.01F : 0.0F));
        boolean powered = engine && getPower() >= 0.9F;

        double forward = keys == null ? 0.0D : axis(keys, EnumKeybind.HELI_FORWARD, EnumKeybind.HELI_BACK);
        double strafe = keys == null ? 0.0D : axis(keys, EnumKeybind.HELI_LEFT, EnumKeybind.HELI_RIGHT);
        double lift = keys == null ? -0.5D : axis(keys, EnumKeybind.HELI_UP, EnumKeybind.HELI_DOWN);
        if (engine) {
            burn(forward != 0.0D || strafe != 0.0D || lift > 0.0D ? FUEL_FULL : FUEL_IDLE);
        }

        boolean settled = grounded && (!powered || lift <= 0.0D);
        float before = getYRot();
        float wantedPitch = 0.0F;
        float wantedBank = 0.0F;
        if (settled) {
            this.yawRate = 0.0F;
        } else {
            if (powered) {
                wantedPitch = (float) (forward * (forward > 0.0D ? MAX_TILT_FORWARD : MAX_TILT_BACK));
                wantedBank = (float) (-strafe * MAX_BANK);
            }
            float error = pilot == null ? 0.0F : Mth.degreesDifference(before, pilot.getYRot());
            this.yawRate = Mth.clamp((this.yawRate + Mth.clamp(error * 0.28F, -1.2F, 1.2F)) * 0.68F, -MAX_YAW_RATE, MAX_YAW_RATE);
            setYRot(before + this.yawRate);
        }
        setXRot(Mth.approach(getXRot(), wantedPitch, TILT_RATE));
        setRoll(Mth.approach(getRoll(), Mth.clamp(wantedBank + this.yawRate * 3.0F, -35.0F, 35.0F), BANK_RATE));

        if (settled) {
            moveThrough(server, new Vec3(0.0D, -0.08D, 0.0D));
            setDeltaMovement(Vec3.ZERO);
        } else {
            moveThrough(server, flightStep(lift, powered, forward == 0.0D && strafe == 0.0D));
        }

        if (pilot != null) {
            Vec3 aim = Gunnery.aimPoint(this, pilot, AIM_RANGE);
            aimGun(aim);
            if (keys.getKeyPressed(EnumKeybind.GUN_PRIMARY)) {
                fireGun(server, pilot);
            }
            if (keys.getKeyPressed(EnumKeybind.GUN_SECONDARY)) {
                fireRocket(server, pilot, aim);
            }
        }
    }

    /** Ein Tick Flugmechanik: Neigung erzeugt Vortrieb, Widerstand begrenzt ihn, der Pilot stellt die Steigrate. */
    private Vec3 flightStep(double lift, boolean powered, boolean hovering) {
        Vec3 velocity = getDeltaMovement();
        double heading = Math.toRadians(getYRot());
        double pitch = Math.toRadians(getXRot());
        double bank = Math.toRadians(getRoll());
        double ahead = powered ? Math.sin(pitch) * TILT_THRUST : 0.0D;
        double aside = powered ? -Math.sin(bank) * TILT_THRUST : 0.0D;
        double vx = velocity.x - Math.sin(heading) * ahead + Math.cos(heading) * aside;
        double vz = velocity.z + Math.cos(heading) * ahead + Math.sin(heading) * aside;
        double speed = Math.sqrt(vx * vx + vz * vz);
        double drag = 1.0D - DRAG_LINEAR - DRAG_QUADRATIC * speed - (hovering && powered ? HOVER_BRAKE : 0.0D);

        double target = -AUTOROTATION;
        if (powered) {
            target = lift > 0.0D ? lift * CLIMB_RATE : lift * SINK_RATE;
            target -= TILT_LIFT_LOSS * (1.0D - Math.cos(pitch) * Math.cos(bank));
        }
        if (heightAboveGround() < FLARE_HEIGHT) {
            target = Math.max(target, -FLARE_RATE);
        }
        return new Vec3(vx * drag, velocity.y + (target - velocity.y) * VERTICAL_RESPONSE, vz * drag);
    }

    // -- Waffen -----------------------------------------------------------------------

    private Vec3 gunPivot() { return onBody(0.0D, GUN_Y, GUN_Z); }

    private Vec3 gunDirection() { return Vec3.directionFromRotation(getGunPitch(), getYRot() + getGunYaw()); }

    private Vec3 muzzle() { return gunPivot().add(gunDirection().scale(GUN_LENGTH)); }

    private void aimGun(Vec3 point) {
        Vec3 path = point.subtract(gunPivot());
        float yaw = Mth.clamp(Mth.wrapDegrees(Gunnery.yawOf(path) - getYRot()), -GUN_YAW_LIMIT, GUN_YAW_LIMIT);
        float pitch = Mth.clamp(Gunnery.pitchOf(path), GUN_UP + getXRot(), GUN_DOWN);
        this.entityData.set(GUN_YAW, Mth.approach(getGunYaw(), yaw, GUN_SLEW));
        this.entityData.set(GUN_PITCH, Mth.approach(getGunPitch(), pitch, GUN_SLEW));
    }

    private void fireGun(ServerLevel server, Player pilot) {
        if (this.gunCooldown > 0 || takeRound(0) == null) {
            return;
        }
        this.gunCooldown = GUN_INTERVAL;
        Gunnery.fire(server, this, pilot, XFactoryTurret.dgk_normal, GUN_DAMAGE, 0.012F, muzzle(), gunDirection());
        server.broadcastEntityEvent(this, EVENT_GUN);
        playSound(server, muzzle(), "hbm:turret.howard_fire", 3.0F, 1.0F + this.random.nextFloat() * 0.15F);
    }

    private void fireRocket(ServerLevel server, Player pilot, Vec3 aim) {
        if (this.rocketCooldown > 0) {
            return;
        }
        Item rocket = takeRound(1);
        if (rocket == null) {
            return;
        }
        this.rocketCooldown = ROCKET_INTERVAL;
        this.rocketSide = !this.rocketSide;
        Vec3 pod = onBody(this.rocketSide ? POD.x : -POD.x, POD.y, POD.z);
        Vec3 direction = aim.subtract(pod).normalize();
        if (direction.dot(nose()) < 0.8D) {
            direction = nose();
        }
        BulletConfig config = configOf(rocket);
        Gunnery.fire(server, this, pilot, config, ROCKET_DAMAGE * config.damageMult, 0.01F, pod, direction);
        server.broadcastEntityEvent(this, this.rocketSide ? EVENT_ROCKET_LEFT : EVENT_ROCKET_RIGHT);
        playSound(server, pod, "hbm:turret.richard_fire", 4.0F, 1.0F);
    }

    private static BulletConfig configOf(Item rocket) {
        for (BulletConfig config : XFactoryRocket.rocket_rpzb) {
            if (config.ammo != null && config.ammo.getItem() == rocket) {
                return config;
            }
        }
        return XFactoryRocket.rocket_rpzb[0];
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_GUN) {
            Gunnery.flash(level(), muzzle(), gunDirection(), getDeltaMovement(), 5, 0.6D);
        } else if (id == EVENT_ROCKET_LEFT || id == EVENT_ROCKET_RIGHT) {
            Gunnery.backblast(level(), onBody(id == EVENT_ROCKET_LEFT ? POD.x : -POD.x, POD.y, POD.z - 1.6D),
                    nose().scale(-1.0D), 12);
        } else {
            super.handleEntityEvent(id);
        }
    }

    // -- Anzeige -----------------------------------------------------------------------

    @Override
    protected void clientTick() {
        super.clientTick();
        this.lastRotorAngle = this.rotorAngle;
        this.rotorAngle += getPower() * 48.0F;
        double height = heightAboveGround();
        if (getPower() > 0.4F && height < 14.0D) {
            downwash((1.0D - height / 14.0D) * getPower(), getY() - height);
        }
    }

    /** Abwind: je naeher am Boden, desto mehr Staub drueckt der Rotor nach aussen. */
    private void downwash(double strength, double groundY) {
        for (int i = 0; i < (int) (10.0D * strength); i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double radius = 2.0D + this.random.nextDouble() * 6.0D;
            double push = (0.5D + this.random.nextDouble() * 0.6D) * strength;
            level().addParticle(ParticleTypes.CLOUD, getX() + Math.cos(angle) * radius, groundY + 0.3D,
                    getZ() + Math.sin(angle) * radius, Math.cos(angle) * push, 0.02D, Math.sin(angle) * push);
        }
    }
}

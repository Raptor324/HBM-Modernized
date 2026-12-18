package com.hbm_m.entity.vehicle;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Fahrzeug auf Raedern oder Ketten. W beschleunigt, S bremst und faehrt rueckwaerts, A/D lenken. Gerechnet wird auf dem
 * Server, das Fahrzeug folgt dem Gelaende und steigt einzelne Bloecke hoch.
 *
 * <p>Der eigene Trefferkoerper ist quadratisch und deckt nur die Mitte. Bug und Heck haelt {@link #blockedProbes} aus
 * Waenden heraus.
 */
public abstract class GroundVehicle extends VehicleEntity {

    private static final EntityDataAccessor<Float> STEER = SynchedEntityData.defineId(GroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(GroundVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(GroundVehicle.class, EntityDataSerializers.FLOAT);

    private static final double GRAVITY = 0.08D;
    private static final double ROLLING_DRAG = 0.985D;

    /**
     * Fahrwerte in Bloecken und Ticks.
     *
     * @param maxSpeed    Hoechstfahrt, 1,0 sind 72 km/h
     * @param maxSteer    groesster Einschlag in Grad, bei Ketten die Drehung pro Tick
     * @param wheelbase   Abstand der vordersten Achse vom Drehpunkt
     * @param tracked     Ketten: lenkt auch im Stand
     * @param probes      Pruefpunkte entlang des Rumpfs, ausserhalb des eigenen Trefferkoerpers
     * @param probeWidth  halbe Breite der Pruefpunkte
     * @param probeTop    Hoehe des Rumpfs ueber dem Boden
     * @param groundReach halbe Laenge, ueber die die Neigung gemessen wird
     * @param fuelIdle    Verbrauch im Stand in mB pro Tick
     * @param fuelFull    Verbrauch unter Last in mB pro Tick
     */
    public record Chassis(double maxSpeed, double maxReverse, double acceleration, double braking,
                          float maxSteer, float steerRate, double wheelbase, boolean tracked,
                          double[] probes, double probeWidth, double probeTop, double groundReach, double groundWidth,
                          float attitudeRate, double fuelIdle, double fuelFull) {
    }

    private double speed;
    private float travel;
    private float lastTravel;
    private float turnTravel;
    private float lastTurnTravel;
    private float lastYaw;

    protected GroundVehicle(EntityType<? extends GroundVehicle> type, Level level) {
        super(type, level);
        //? if < 1.21.1 {
        setMaxUpStep(1.1F);
        //?}
    }

    //? if >= 1.21.1 {
    /*@Override
    public float maxUpStep() {
        return 1.1F;
    }
    *///?}

    protected abstract Chassis chassis();

    /** Auspuff im Fahrzeugraum. */
    protected abstract Vec3 exhaustPipe();

    /** Falsch, solange das Fahrzeug fest steht, etwa mit ausgefahrenem Mast. */
    protected boolean mayDrive() { return true; }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(STEER, 0.0F);
        this.entityData.define(SPEED, 0.0F);
        this.entityData.define(ROLL, 0.0F);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STEER, 0.0F);
        builder.define(SPEED, 0.0F);
        builder.define(ROLL, 0.0F);
    }
    *///?}

    public float getSteer() { return this.entityData.get(STEER); }
    /** Fahrt in Bloecken pro Tick, rueckwaerts negativ. */
    public float getDriveSpeed() { return this.entityData.get(SPEED); }
    public float getRoll() { return this.entityData.get(ROLL); }
    protected double speed() { return this.speed; }

    @Override
    public boolean isEngineRunning() { return super.isEngineRunning() || Math.abs(getDriveSpeed()) > 0.02F; }

    @Override
    public float engineLoad() { return Mth.clamp(Math.abs(getDriveSpeed()) / (float) chassis().maxSpeed(), 0.0F, 1.0F); }

    @Override
    public String speedLine() {
        return Math.round(Math.abs(getDriveSpeed()) * 72.0F) + " KM/H " + (getDriveSpeed() < -0.01F ? "R" : "D");
    }

    /** Zurueckgelegter Weg in Bloecken, fuer Raeder und Ketten. */
    public float getTravel(float partialTick) { return Mth.lerp(partialTick, this.lastTravel, this.travel); }
    /** Aufsummierte Drehung in Grad, damit Ketten beim Wenden gegenlaeufig laufen. */
    public float getTurnTravel(float partialTick) { return Mth.lerp(partialTick, this.lastTurnTravel, this.turnTravel); }

    @Override
    protected void serverTick(ServerLevel server) {
        drive(server);
    }

    @Override
    protected void clientTick() {
        this.lastTravel = this.travel;
        this.lastTurnTravel = this.turnTravel;
        this.travel += getDriveSpeed();
        this.turnTravel += Mth.degreesDifference(this.lastYaw, getYRot());
        this.lastYaw = getYRot();
        exhaust();
    }

    /** Dieselqualm, unter Fahrt dichter, dazu Staub hinter dem Fahrzeug. */
    private void exhaust() {
        double speedAbs = Math.abs(getDriveSpeed());
        if (isVehicle() && hasFuel() && this.tickCount % (speedAbs > 0.1D ? 2 : 6) == 0) {
            Vec3 pipe = exhaustPipe();
            Vec3 at = onBody(pipe.x, pipe.y, pipe.z);
            level().addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0.0D, 0.06D, 0.0D);
        }
        Chassis chassis = chassis();
        if (speedAbs > 0.2D) {
            for (int side = -1; side <= 1; side += 2) {
                Vec3 at = onBody(side * chassis.probeWidth(), 0.1D, -chassis.groundReach() * this.random.nextDouble());
                level().addParticle(ParticleTypes.POOF, at.x, at.y, at.z, 0.0D, 0.02D, 0.0D);
            }
        }
        if (getHealthFraction() < 0.5F) {
            Vec3 at = onBody(0.0D, chassis.probeTop() * 0.8D, 0.0D);
            level().addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0.0D, 0.1D, 0.0D);
        }
    }

    private void drive(ServerLevel server) {
        Chassis chassis = chassis();
        Player driver = getDriver();
        double throttle = 0.0D;
        double steering = 0.0D;
        if (driver != null && hasFuel()) {
            if (mayDrive()) {
                HbmPlayerProps keys = HbmPlayerProps.get(driver);
                throttle = axis(keys, EnumKeybind.HELI_FORWARD, EnumKeybind.HELI_BACK);
                steering = axis(keys, EnumKeybind.HELI_LEFT, EnumKeybind.HELI_RIGHT);
            }
            boolean load = throttle != 0.0D || chassis.tracked() && steering != 0.0D;
            burn(load ? chassis.fuelFull() : chassis.fuelIdle());
        }

        if (throttle > 0.0D) {
            this.speed = Math.min(chassis.maxSpeed(), this.speed + (this.speed < 0.0D ? chassis.braking() : chassis.acceleration()));
        } else if (throttle < 0.0D) {
            this.speed = Math.max(-chassis.maxReverse(), this.speed - (this.speed > 0.0D ? chassis.braking() : chassis.acceleration()));
        } else {
            this.speed *= mayDrive() ? ROLLING_DRAG : 0.8D;
            if (Math.abs(this.speed) < 0.004D) {
                this.speed = 0.0D;
            }
        }

        float steer = Mth.approach(getSteer(), (float) (steering * chassis.maxSteer()), chassis.steerRate());
        this.entityData.set(STEER, steer);
        float turn = chassis.tracked()
                ? (this.speed < -0.01D ? -steer : steer)
                : (float) Math.toDegrees(this.speed * Math.tan(Math.toRadians(steer)) / chassis.wheelbase());

        float oldYaw = getYRot();
        float newYaw = oldYaw - turn;
        double heading = Math.toRadians(newYaw);
        double dx = -Math.sin(heading) * this.speed;
        double dz = Math.cos(heading) * this.speed;
        // Nur ablehnen, was es schlimmer macht: aus einer Beruehrung muss man wieder herausfahren koennen.
        if ((this.speed != 0.0D || turn != 0.0F)
                && blockedProbes(getX() + dx, getZ() + dz, newYaw) > blockedProbes(getX(), getZ(), oldYaw)) {
            this.speed = 0.0D;
            dx = 0.0D;
            dz = 0.0D;
        } else {
            setYRot(newYaw);
        }

        double fall = onGround() ? -GRAVITY : Math.max(-1.2D, getDeltaMovement().y - GRAVITY);
        Vec3 step = new Vec3(dx, fall, dz);
        move(MoverType.SELF, step);
        setDeltaMovement(step);
        if (this.horizontalCollision) {
            this.speed *= 0.4D;
        }
        this.entityData.set(SPEED, (float) this.speed);
        followGround(server);
    }

    /** Wie viele Stellen von Bug und Heck in dieser Lage in Bloecken stecken. Stufen bis zur Radhoehe zaehlen nicht. */
    private int blockedProbes(double x, double z, float yaw) {
        Chassis chassis = chassis();
        double heading = Math.toRadians(yaw);
        double slope = Math.tan(Math.toRadians(getXRot()));
        double half = chassis.probeWidth();
        int blocked = 0;
        for (double offset : chassis.probes()) {
            double px = x - Math.sin(heading) * offset;
            double py = getY() - slope * offset;
            double pz = z + Math.cos(heading) * offset;
            AABB box = new AABB(px - half, py + 1.3D, pz - half, px + half, py + chassis.probeTop(), pz + half);
            for (VoxelShape shape : level().getBlockCollisions(this, box)) {
                if (!shape.isEmpty()) {
                    blocked++;
                    break;
                }
            }
        }
        return blocked;
    }

    /** Neigt das Fahrzeug nach dem Gelaende unter Bug und Heck sowie unter beiden Seiten. */
    private void followGround(ServerLevel server) {
        Chassis chassis = chassis();
        double heading = Math.toRadians(getYRot());
        double fx = -Math.sin(heading);
        double fz = Math.cos(heading);
        double reach = chassis.groundReach();
        double width = chassis.groundWidth();
        double front = groundAt(server, getX() + fx * reach, getZ() + fz * reach);
        double rear = groundAt(server, getX() - fx * reach, getZ() - fz * reach);
        double left = groundAt(server, getX() + fz * width, getZ() - fx * width);
        double right = groundAt(server, getX() - fz * width, getZ() + fx * width);
        float slope = (float) Math.toDegrees(Math.atan2(Mth.clamp(rear - front, -4.0D, 4.0D), reach * 2.0D));
        float bank = (float) Math.toDegrees(Math.atan2(Mth.clamp(right - left, -1.0D, 1.0D), width * 2.0D));
        setXRot(Mth.approach(getXRot(), Mth.clamp(slope, -30.0F, 30.0F), chassis.attitudeRate()));
        this.entityData.set(ROLL, Mth.approach(getRoll(), Mth.clamp(bank, -10.0F, 10.0F), chassis.attitudeRate()));
    }

    /** Oberkante des Bodens nahe der Fahrzeughoehe. Die Heightmap taugt hier nicht, sie liefert Daecher und Baeume. */
    protected double groundAt(ServerLevel server, double x, double z) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(Mth.floor(x), 0, Mth.floor(z));
        int top = Mth.floor(getY() + 2.0D);
        for (int y = top; y >= top - 6; y--) {
            cursor.setY(y);
            VoxelShape shape = server.getBlockState(cursor).getCollisionShape(server, cursor);
            if (!shape.isEmpty()) {
                return y + shape.max(Direction.Axis.Y);
            }
        }
        return top - 6;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity passenger) {
        Vec3 door = onBody(chassis().probeWidth() + 1.6D, 0.0D, seat().z);
        if (level() instanceof ServerLevel server) {
            return new Vec3(door.x, groundAt(server, door.x, door.z) + 0.1D, door.z);
        }
        return door.add(0.0D, 0.2D, 0.0D);
    }
}

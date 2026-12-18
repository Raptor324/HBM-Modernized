package com.hbm_m.entity.vehicle;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.missile.MissileAmraamEntity;
import com.hbm_m.item.ModItems;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Flugabwehrfahrzeug: bekaempft in Stellung selbststaendig anfliegende Raketen und feindliche Flugzeuge mit AIM-120.
 * Ohne Radar sieht es nur, was in {@link #OPTICAL_RANGE} vorbeikommt.
 */
public abstract class SamVehicle extends MountedVehicle {

    private static final EntityDataAccessor<Float> LAUNCHER_YAW = SynchedEntityData.defineId(SamVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> RADAR = SynchedEntityData.defineId(SamVehicle.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> TARGET_RANGE = SynchedEntityData.defineId(SamVehicle.class, EntityDataSerializers.INT);

    private static final byte EVENT_LAUNCH = 70;

    private static final double OPTICAL_RANGE = 500.0D;
    private static final float LAUNCHER_SPEED = 4.0F;
    private static final float AIM_TOLERANCE = 8.0F;
    private static final int SCAN_INTERVAL = 5;
    private static final int LAUNCH_INTERVAL = 30;

    private int launchCooldown;
    private int nextTube;
    private float lastLauncherYaw;
    @Nullable
    private Entity target;

    protected SamVehicle(EntityType<? extends SamVehicle> type, Level level) {
        super(type, level);
    }

    /** Zahl der Startbehaelter, zugleich der Platz fuer Raketen. */
    protected abstract int tubes();

    /** Muendung eines Behaelters im Fahrzeugraum. */
    protected abstract Vec3 tubeMouth(int tube);

    /** Startrichtung in der Welt. */
    protected abstract Vec3 launchDirection();

    /** Falsch bei Senkrechtstart, dann muss der Werfer nicht aufs Ziel drehen. */
    protected abstract boolean turnsToTarget();

    protected abstract boolean hasRadar(ServerLevel server);

    @Override
    protected List<Weapon> createWeapons() {
        return List.of(new Weapon("AIM-120", List.of(ModItems.MISSILE_AMRAAM.get()), 1, tubes()));
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(LAUNCHER_YAW, 0.0F);
        this.entityData.define(RADAR, false);
        this.entityData.define(TARGET_RANGE, 0);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LAUNCHER_YAW, 0.0F);
        builder.define(RADAR, false);
        builder.define(TARGET_RANGE, 0);
    }
    *///?}

    /** Werferwinkel gegen das Fahrgestell, im Uhrzeigersinn. */
    public float getLauncherYaw() { return this.entityData.get(LAUNCHER_YAW); }
    public float getLauncherYaw(float partialTick) { return Mth.rotLerp(partialTick, this.lastLauncherYaw, getLauncherYaw()); }

    @Override
    public String statusLine() {
        if (!isDeployed()) {
            return "TRAVEL";
        }
        int range = this.entityData.get(TARGET_RANGE);
        return (this.entityData.get(RADAR) ? "RADAR LINK" : "NO RADAR") + (range > 0 ? "  TARGET " + range + " M" : "  SEARCH");
    }

    @Override
    protected boolean mayDrive() { return super.mayDrive() && Math.abs(getLauncherYaw()) < 0.5F; }

    @Override
    protected void serverTick(ServerLevel server) {
        super.serverTick(server);
        if (!isReady()) {
            this.target = null;
            this.entityData.set(TARGET_RANGE, 0);
            turnLauncher(0.0F);
        }
    }

    @Override
    protected void clientTick() {
        super.clientTick();
        this.lastLauncherYaw = getLauncherYaw();
    }

    private void turnLauncher(float yaw) {
        if (turnsToTarget()) {
            this.entityData.set(LAUNCHER_YAW, Gunnery.turn(getLauncherYaw(), yaw, LAUNCHER_SPEED));
        }
    }

    @Override
    protected void operate(ServerLevel server) {
        this.launchCooldown = Math.max(0, this.launchCooldown - 1);
        if (this.tickCount % SCAN_INTERVAL == 0) {
            boolean radar = hasRadar(server);
            this.entityData.set(RADAR, radar);
            this.target = AirPicture.nearestThreat(server, this, position(), radar ? AirPicture.RADAR_RANGE : OPTICAL_RANGE);
            this.entityData.set(TARGET_RANGE, this.target == null ? 0 : (int) this.target.distanceTo(this));
        }
        if (this.target == null || this.target.isRemoved()) {
            this.target = null;
            return;
        }
        float bearing = Mth.wrapDegrees(Gunnery.yawOf(this.target.position().subtract(position())) - getYRot());
        turnLauncher(bearing);
        boolean aimed = !turnsToTarget() || Math.abs(Mth.degreesDifference(getLauncherYaw(), bearing)) < AIM_TOLERANCE;
        if (aimed && this.launchCooldown <= 0 && !AirPicture.isEngaged(server, this.target) && takeRound(0) != null) {
            launch(server, this.target);
        }
    }

    private void launch(ServerLevel server, Entity at) {
        this.launchCooldown = LAUNCH_INTERVAL;
        this.nextTube = (this.nextTube + 1) % tubes();
        Vec3 mouth = tubeMouth(this.nextTube);
        Vec3 muzzle = onBody(mouth.x, mouth.y, mouth.z);
        MissileAmraamEntity missile = new MissileAmraamEntity(ModEntities.MISSILE_AMRAAM.get(), server);
        missile.launch(muzzle, launchDirection(), at);
        missile.setLauncherOwner(getOwner());
        missile.setLaunchFacing(getDirection());
        server.addFreshEntity(missile);
        AirPicture.engage(server, at);
        server.broadcastEntityEvent(this, (byte) (EVENT_LAUNCH + this.nextTube));
        playSound(server, muzzle, "hbm:turret.richard_fire", 5.0F, 0.8F);
        playSound(server, muzzle, "hbm:weapon.missileTakeOff", 5.0F, 1.4F);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id >= EVENT_LAUNCH && id < EVENT_LAUNCH + tubes()) {
            Vec3 mouth = tubeMouth(id - EVENT_LAUNCH);
            Gunnery.backblast(level(), onBody(mouth.x, mouth.y, mouth.z), launchDirection(), 30);
        } else {
            super.handleEntityEvent(id);
        }
    }
}

package com.hbm_m.entity.logic;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.entity.vehicle.AirPicture;
import com.hbm_m.entity.vehicle.MountedVehicle;
import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * NASAMS-3-Radar auf einem Gelaendewagen. Unbewaffnet: es sucht den Himmel bis 12 km ab, fuehrt die NASAMS-Werfer in der
 * Umgebung und warnt Besitzer und Besatzung vor Raketen im Anflug.
 */
public class EntityNasamsRadar extends MountedVehicle implements AirPicture.Source {

    public static final double RADAR_Z = -1.87D;

    private static final EntityDataAccessor<Integer> CONTACTS = SynchedEntityData.defineId(EntityNasamsRadar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> NEAREST = SynchedEntityData.defineId(EntityNasamsRadar.class, EntityDataSerializers.INT);

    private static final Chassis CHASSIS = new Chassis(1.6D, 0.35D, 0.012D, 0.04D, 32.0F, 2.5F, 3.6D, false,
            new double[] {-2.4D, 2.4D}, 0.95D, 2.2D, 1.8D, 0.8D, 2.0F, 0.04D, 0.5D);
    private static final double[] PART_OFFSETS = {-1.8D, 1.8D};
    private static final Vec3 SEAT = new Vec3(0.4D, 0.15D, 0.45D);
    private static final Vec3 EXHAUST = new Vec3(-0.8D, 0.5D, -2.6D);
    private static final float RADAR_SPEED = 12.0F;
    private static final int SCAN_INTERVAL = 10;

    /** Schon gemeldete Raketen. */
    private final Set<UUID> reported = new HashSet<>();

    private float radar;
    private float lastRadar;

    public EntityNasamsRadar(EntityType<? extends EntityNasamsRadar> type, Level level) {
        super(type, level);
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(CONTACTS, 0);
        this.entityData.define(NEAREST, 0);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CONTACTS, 0);
        builder.define(NEAREST, 0);
    }
    *///?}

    @Override public float maxHealth() { return 120.0F; }
    @Override public Fluid fuelType() { return ModFluids.DIESEL.getSource(); }
    @Override public int fuelCapacity() { return 8_000; }
    @Override protected Chassis chassis() { return CHASSIS; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partHeight() { return 2.1F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected Vec3 exhaustPipe() { return EXHAUST; }
    @Override protected String controlsKey() { return "entity.hbm_m.nasams3_radar.controls"; }
    @Override public float cameraDistance() { return 8.0F; }
    @Override protected int deployTicks() { return 40; }
    @Override public boolean isRadarOn() { return isReady(); }

    @Override
    public String statusLine() {
        if (!isDeployed()) {
            return "TRAVEL";
        }
        int contacts = this.entityData.get(CONTACTS);
        return "CONTACTS " + contacts + (contacts > 0 ? "  NEAREST " + this.entityData.get(NEAREST) + " M" : "");
    }

    public int getContacts() { return this.entityData.get(CONTACTS); }
    public float getRadarAngle(float partialTick) { return Mth.lerp(partialTick, this.lastRadar, this.radar); }

    @Override
    protected void operate(ServerLevel server) {
        if (this.tickCount % SCAN_INTERVAL != 0) {
            return;
        }
        List<Entity> contacts = AirPicture.contacts(server, this, position(), AirPicture.RADAR_RANGE);
        double nearest = Double.MAX_VALUE;
        Set<UUID> seen = new HashSet<>();
        for (Entity contact : contacts) {
            seen.add(contact.getUUID());
            double distance = contact.distanceTo(this);
            nearest = Math.min(nearest, distance);
            if (contact instanceof MissileBaseEntity && AirPicture.isThreat(this, contact) && this.reported.add(contact.getUUID())) {
                warn(server, (int) distance);
            }
        }
        this.reported.retainAll(seen);
        this.entityData.set(CONTACTS, contacts.size());
        this.entityData.set(NEAREST, contacts.isEmpty() ? 0 : (int) nearest);
    }

    private void warn(ServerLevel server, int distance) {
        Component message = Component.translatable("message.hbm_m.vehicle.incoming", distance);
        Player driver = getDriver();
        Player owner = getOwner() == null ? null : server.getPlayerByUUID(getOwner());
        if (driver != null) {
            driver.displayClientMessage(message, true);
        }
        if (owner != null && owner != driver) {
            owner.displayClientMessage(message, true);
        }
        playSound(server, position(), "hbm:block.sonarPing", 3.0F, 1.0F);
    }

    @Override
    protected void serverTick(ServerLevel server) {
        super.serverTick(server);
        if (!isReady()) {
            this.entityData.set(CONTACTS, 0);
        }
    }

    @Override
    protected void clientTick() {
        super.clientTick();
        if (isReady()) {
            this.lastRadar = this.radar;
            this.radar += RADAR_SPEED;
        } else {
            this.radar %= 360.0F;
            this.lastRadar = this.radar;
            this.radar = Mth.approach(this.radar, this.radar > 180.0F ? 360.0F : 0.0F, RADAR_SPEED);
        }
    }
}

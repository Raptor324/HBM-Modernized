package com.hbm_m.entity.logic;

import com.hbm_m.entity.vehicle.AirPicture;
import com.hbm_m.entity.vehicle.SamVehicle;
import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * NASAMS-3-Werfer: sechs AIM-120 in schraegen Startbehaeltern auf einem drehbaren Werfer.
 *
 * <p>Das Fahrzeug hat kein eigenes Radar. Steht ein NASAMS-Radar oder ein Radar-Kommandofahrzeug in der Naehe in
 * Stellung, schiesst es auf 12 km, sonst nur auf Sicht.
 */
public class EntityNasamsLauncher extends SamVehicle {

    /** Lage der Drehachsen im Fahrzeugraum, aus dem Modell gemessen. */
    public static final double TURNTABLE_Z = -2.0D;
    public static final double HINGE_Y = 3.0D;
    public static final double HINGE_Z = -1.9D;
    /** Anstellwinkel der Behaelter in Feuerstellung. So sind sie auch modelliert. */
    public static final float TUBE_ELEVATION = 30.0F;

    private static final Chassis CHASSIS = new Chassis(1.1D, 0.25D, 0.008D, 0.03D, 30.0F, 2.0F, 4.7D, false,
            new double[] {-3.6D, 3.6D}, 1.25D, 3.4D, 2.9D, 1.1D, 1.2F, 0.05D, 0.8D);
    private static final double[] PART_OFFSETS = {-2.9D, 2.9D};
    private static final Vec3 SEAT = new Vec3(0.65D, 1.2D, 3.0D);
    private static final Vec3 EXHAUST = new Vec3(-0.9D, 3.4D, 1.7D);

    public EntityNasamsLauncher(EntityType<? extends EntityNasamsLauncher> type, Level level) {
        super(type, level);
    }

    @Override public float maxHealth() { return 250.0F; }
    @Override public Fluid fuelType() { return ModFluids.DIESEL.getSource(); }
    @Override public int fuelCapacity() { return 12_000; }
    @Override protected Chassis chassis() { return CHASSIS; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partHeight() { return 3.4F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected Vec3 exhaustPipe() { return EXHAUST; }
    @Override protected String controlsKey() { return "entity.hbm_m.nasams3_launcher.controls"; }
    @Override protected int deployTicks() { return 80; }
    @Override protected int tubes() { return 6; }
    @Override protected boolean turnsToTarget() { return true; }
    @Override protected boolean hasRadar(ServerLevel server) { return AirPicture.hasRadarLink(server, this); }

    @Override
    protected Vec3 launchDirection() { return Vec3.directionFromRotation(-TUBE_ELEVATION, getYRot() + getLauncherYaw()); }

    @Override
    protected Vec3 tubeMouth(int tube) {
        double side = (tube % 3 - 1) * 0.75D;
        boolean upper = tube >= 3;
        double reach = (upper ? -0.65D : -0.2D) - TURNTABLE_Z;
        double yaw = Math.toRadians(getLauncherYaw());
        return new Vec3(side * Math.cos(yaw) - reach * Math.sin(yaw), upper ? 5.25D : 4.5D,
                TURNTABLE_Z + reach * Math.cos(yaw) + side * Math.sin(yaw));
    }
}

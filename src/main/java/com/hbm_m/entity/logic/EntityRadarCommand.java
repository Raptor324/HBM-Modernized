package com.hbm_m.entity.logic;

import com.hbm_m.entity.vehicle.AirPicture;
import com.hbm_m.entity.vehicle.SamVehicle;
import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Mobiles Radar-Kommandofahrzeug: Suchradar am Teleskopmast und acht Senkrechtstartzellen auf einem Fahrgestell.
 *
 * <p>Es verteidigt sich selbst und fuehrt zugleich NASAMS-Werfer in der Umgebung.
 */
public class EntityRadarCommand extends SamVehicle implements AirPicture.Source {

    public static final double ANTENNA_Z = 2.4D;
    /** So weit verschwindet der Mast zum Fahren im Aufbau. */
    public static final double MAST_TRAVEL = 1.7D;
    /** Hier klappen die Startzellen auf die Ladeflaeche. */
    public static final double CELL_HINGE_Y = 1.75D;
    public static final double CELL_HINGE_Z = -4.2D;

    private static final float ANTENNA_SPEED = 9.0F;
    private static final double[] CELL_X = {1.0D, 0.28D, -0.28D, -1.0D};

    private static final Chassis CHASSIS = new Chassis(0.97D, 0.22D, 0.006D, 0.025D, 26.0F, 1.8F, 6.0D, false,
            new double[] {-5.0D, -2.6D, 2.6D, 5.2D}, 1.4D, 3.2D, 4.2D, 1.2D, 1.0F, 0.05D, 0.9D);
    private static final double[] PART_OFFSETS = {-4.2D, 4.3D};
    private static final Vec3 SEAT = new Vec3(0.7D, 0.75D, 4.7D);
    private static final Vec3 EXHAUST = new Vec3(-1.1D, 2.9D, 3.5D);

    private float antenna;
    private float lastAntenna;

    public EntityRadarCommand(EntityType<? extends EntityRadarCommand> type, Level level) {
        super(type, level);
    }

    @Override public float maxHealth() { return 300.0F; }
    @Override public Fluid fuelType() { return ModFluids.DIESEL.getSource(); }
    @Override public int fuelCapacity() { return 16_000; }
    @Override protected Chassis chassis() { return CHASSIS; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partHeight() { return 3.0F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected Vec3 exhaustPipe() { return EXHAUST; }
    @Override protected String controlsKey() { return "entity.hbm_m.mobile_radar_command_vehicle.controls"; }
    @Override public float cameraDistance() { return 13.0F; }
    @Override protected int deployTicks() { return 120; }
    @Override protected int tubes() { return 8; }
    @Override protected boolean turnsToTarget() { return false; }
    @Override protected boolean hasRadar(ServerLevel server) { return true; }
    @Override public boolean isRadarOn() { return isReady(); }
    @Override protected Vec3 launchDirection() { return new Vec3(0.0D, 1.0D, 0.0D); }

    @Override
    protected Vec3 tubeMouth(int tube) { return new Vec3(CELL_X[tube % 4], 4.0D, tube < 4 ? -4.9D : -5.6D); }

    public float getAntenna(float partialTick) { return Mth.lerp(partialTick, this.lastAntenna, this.antenna); }

    @Override
    protected void clientTick() {
        super.clientTick();
        if (isReady()) {
            this.lastAntenna = this.antenna;
            this.antenna += ANTENNA_SPEED;
        } else {
            // Zum Einfahren auf dem kuerzesten Weg nach vorn drehen.
            this.antenna %= 360.0F;
            this.lastAntenna = this.antenna;
            this.antenna = Mth.approach(this.antenna, this.antenna > 180.0F ? 360.0F : 0.0F, ANTENNA_SPEED);
        }
    }
}

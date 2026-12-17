package com.hbm_m.entity.logic;

import java.util.List;

import com.hbm_m.entity.vehicle.GroundVehicle;
import com.hbm_m.entity.vehicle.Gunnery;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.weapon.sedna.BulletConfig;
import com.hbm_m.item.weapon.sedna.WeaponItems;
import com.hbm_m.item.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm_m.item.weapon.sedna.factory.XFactory762mm;
import com.hbm_m.item.weapon.sedna.factory.XFactoryTurret;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Leopard 2A8: Kampfpanzer mit 120-mm-Glattrohrkanone und achsparallelem 7,62-mm-MG.
 *
 * <p>Der Fahrer ist zugleich Richtschuetze: W/S und A/D bewegen die Wanne, Turm und Rohr folgen dem Blick. Auf Ketten
 * dreht der Panzer auch auf der Stelle. Die linke Waffentaste schiesst die Kanone, die rechte das MG.
 */
public class EntityLeopard2 extends GroundVehicle {

    /** Lage der Drehachsen im Fahrzeugraum, aus dem Modell gemessen. */
    public static final double TURRET_Z = 0.6D;
    public static final double GUN_Y = 1.95D;
    public static final double GUN_Z = 2.4D;
    public static final double[] WHEELS = {-2.26D, -1.40D, -0.60D, 0.22D, 1.0D, 1.77D, 2.62D};
    public static final double WHEEL_Y = 0.4D;

    private static final EntityDataAccessor<Float> TURRET_YAW = SynchedEntityData.defineId(EntityLeopard2.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> GUN_PITCH = SynchedEntityData.defineId(EntityLeopard2.class, EntityDataSerializers.FLOAT);

    private static final byte EVENT_CANNON = 60;
    private static final byte EVENT_COAX = 61;

    /** 68 km/h vorwaerts, 31 km/h rueckwaerts wie beim Vorbild. Der Tank reicht bei voller Fahrt rund 13 Minuten. */
    private static final Chassis CHASSIS = new Chassis(0.94D, 0.43D, 0.012D, 0.04D, 2.4F, 0.3F, 1.0D, true,
            new double[] {-3.2D, 3.1D}, 1.5D, 2.4D, 2.8D, 1.3D, 2.0F, 0.08D, 1.2D);
    private static final double[] PART_OFFSETS = {-2.6D, 2.6D};
    private static final Vec3 SEAT = new Vec3(-0.5D, 1.35D, 0.3D);
    private static final Vec3 EXHAUST = new Vec3(0.9D, 1.5D, -3.9D);

    private static final float TURRET_SPEED = 3.0F;
    private static final float GUN_SPEED = 1.5F;
    private static final float GUN_UP = -20.0F;
    private static final float GUN_DOWN = 9.0F;
    private static final double BARREL_LENGTH = 4.7D;
    private static final double AIM_RANGE = 400.0D;
    private static final int RELOAD_TICKS = 100;
    private static final float CANNON_DAMAGE = 60.0F;
    private static final int COAX_INTERVAL = 2;
    private static final float COAX_DAMAGE = 8.0F;

    private int cannonCooldown;
    private int coaxCooldown;
    private float lastTurretYaw;
    private float lastGunPitch;
    private float recoil;
    private float lastRecoil;

    public EntityLeopard2(EntityType<? extends EntityLeopard2> type, Level level) {
        super(type, level);
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(TURRET_YAW, 0.0F);
        this.entityData.define(GUN_PITCH, 0.0F);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TURRET_YAW, 0.0F);
        builder.define(GUN_PITCH, 0.0F);
    }
    *///?}

    @Override
    protected List<Weapon> createWeapons() {
        return List.of(
                new Weapon("CANNON", List.of(ModItems.AMMO_SHELL.get(), ModItems.AMMO_SHELL_EXPLOSIVE.get(),
                        ModItems.AMMO_SHELL_APFSDS_T.get(), ModItems.AMMO_SHELL_APFSDS_DU.get(), ModItems.AMMO_SHELL_W9.get()), 1, 4),
                new Weapon("MG 7.62", List.of(WeaponItems.ammo(EnumAmmo.R762_FMJ), WeaponItems.ammo(EnumAmmo.R762_AP)), 1, 4));
    }

    @Override public float maxHealth() { return 600.0F; }
    @Override public Fluid fuelType() { return ModFluids.DIESEL.getSource(); }
    @Override public int fuelCapacity() { return 16_000; }
    @Override protected Chassis chassis() { return CHASSIS; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partHeight() { return 2.3F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected Vec3 exhaustPipe() { return EXHAUST; }
    @Override protected String controlsKey() { return "entity.hbm_m.leopard2a8.controls"; }
    @Override public float cameraDistance() { return 9.0F; }

    @Override
    public String statusLine() {
        return this.cannonCooldown > 0 ? "RELOAD" : "READY";
    }

    /** Verbundpanzerung: kleine Kaliber prallen fast wirkungslos ab. */
    @Override
    protected float damageFactor(DamageSource source, float amount) {
        return amount < 12.0F ? 0.1F : 0.5F;
    }

    /** Turmwinkel gegen die Wanne, im Uhrzeigersinn. */
    public float getTurretYaw(float partialTick) { return Mth.rotLerp(partialTick, this.lastTurretYaw, this.entityData.get(TURRET_YAW)); }
    /** Rohrwinkel gegen die Wanne, nach unten positiv. */
    public float getGunPitch(float partialTick) { return Mth.lerp(partialTick, this.lastGunPitch, this.entityData.get(GUN_PITCH)); }
    public float getRecoil(float partialTick) { return Mth.lerp(partialTick, this.lastRecoil, this.recoil); }

    @Override
    protected void serverTick(ServerLevel server) {
        super.serverTick(server);
        this.cannonCooldown = Math.max(0, this.cannonCooldown - 1);
        this.coaxCooldown = Math.max(0, this.coaxCooldown - 1);
        Player driver = getDriver();
        if (driver == null) {
            return;
        }
        // Die Waffenanlage ist elektrisch und geht auch mit leerem Tank.
        aim(Gunnery.aimPoint(this, driver, AIM_RANGE));
        HbmPlayerProps keys = HbmPlayerProps.get(driver);
        if (keys.getKeyPressed(EnumKeybind.GUN_PRIMARY)) {
            fireCannon(server, driver);
        }
        if (keys.getKeyPressed(EnumKeybind.GUN_SECONDARY)) {
            fireCoax(server, driver);
        }
    }

    @Override
    protected void clientTick() {
        super.clientTick();
        this.lastTurretYaw = this.entityData.get(TURRET_YAW);
        this.lastGunPitch = this.entityData.get(GUN_PITCH);
        this.lastRecoil = this.recoil;
        this.recoil = Math.max(0.0F, this.recoil - 0.08F);
        this.cannonCooldown = Math.max(0, this.cannonCooldown - 1);
    }

    private void aim(Vec3 point) {
        Vec3 path = point.subtract(gunPivot());
        float yaw = Mth.wrapDegrees(Gunnery.yawOf(path) - getYRot());
        float turret = Gunnery.turn(this.entityData.get(TURRET_YAW), yaw, TURRET_SPEED);
        this.entityData.set(TURRET_YAW, turret);
        // Die Wannenneigung wirkt je nach Turmstellung voll, gar nicht oder umgekehrt auf das Rohr.
        float hull = getXRot() * Mth.cos((float) Math.toRadians(turret));
        float pitch = Mth.clamp(Gunnery.pitchOf(path) - hull, GUN_UP, GUN_DOWN);
        this.entityData.set(GUN_PITCH, Mth.approach(this.entityData.get(GUN_PITCH), pitch, GUN_SPEED));
    }

    private Vec3 gunDirection() {
        float turret = this.entityData.get(TURRET_YAW);
        float hull = getXRot() * Mth.cos((float) Math.toRadians(turret));
        return Vec3.directionFromRotation(this.entityData.get(GUN_PITCH) + hull, getYRot() + turret);
    }

    private Vec3 gunPivot() {
        double turret = Math.toRadians(this.entityData.get(TURRET_YAW));
        double reach = GUN_Z - TURRET_Z;
        return onBody(-Math.sin(turret) * reach, GUN_Y, TURRET_Z + Math.cos(turret) * reach);
    }

    private Vec3 muzzle() { return gunPivot().add(gunDirection().scale(BARREL_LENGTH)); }

    private void fireCannon(ServerLevel server, Player shooter) {
        if (this.cannonCooldown > 0) {
            return;
        }
        Item shell = takeRound(0);
        if (shell == null) {
            return;
        }
        this.cannonCooldown = RELOAD_TICKS;
        BulletConfig config = configOf(shell);
        Gunnery.fire(server, this, shooter, config, CANNON_DAMAGE * config.damageMult, 0.0F, muzzle(), gunDirection());
        server.broadcastEntityEvent(this, EVENT_CANNON);
        playSound(server, muzzle(), "hbm:turret.jeremy_fire", 8.0F, 0.9F + this.random.nextFloat() * 0.1F);
    }

    private static BulletConfig configOf(Item shell) {
        if (shell == ModItems.AMMO_SHELL_EXPLOSIVE.get()) return XFactoryTurret.shell_explosive;
        if (shell == ModItems.AMMO_SHELL_APFSDS_T.get()) return XFactoryTurret.shell_ap;
        if (shell == ModItems.AMMO_SHELL_APFSDS_DU.get()) return XFactoryTurret.shell_du;
        if (shell == ModItems.AMMO_SHELL_W9.get()) return XFactoryTurret.shell_w9;
        return XFactoryTurret.shell_normal;
    }

    private void fireCoax(ServerLevel server, Player shooter) {
        if (this.coaxCooldown > 0) {
            return;
        }
        Item round = takeRound(1);
        if (round == null) {
            return;
        }
        this.coaxCooldown = COAX_INTERVAL;
        BulletConfig config = round == WeaponItems.ammo(EnumAmmo.R762_AP) ? XFactory762mm.r762_ap : XFactory762mm.r762_fmj;
        Gunnery.fire(server, this, shooter, config, COAX_DAMAGE * config.damageMult, 0.01F,
                gunPivot().add(gunDirection().scale(1.2D)), gunDirection());
        server.broadcastEntityEvent(this, EVENT_COAX);
        playSound(server, gunPivot(), "hbm:turret.howard_fire", 1.5F, 1.4F + this.random.nextFloat() * 0.2F);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_CANNON) {
            this.recoil = 1.0F;
            this.cannonCooldown = RELOAD_TICKS;
            Gunnery.flash(level(), muzzle(), gunDirection(), Vec3.ZERO, 40, 1.2D);
        } else if (id == EVENT_COAX) {
            Gunnery.flash(level(), gunPivot().add(gunDirection().scale(1.2D)), gunDirection(), Vec3.ZERO, 2, 0.4D);
        } else {
            super.handleEntityEvent(id);
        }
    }
}

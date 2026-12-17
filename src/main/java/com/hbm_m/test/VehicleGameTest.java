package com.hbm_m.test;

import java.util.List;

import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.logic.EntityAh64;
import com.hbm_m.entity.logic.EntityDesertDefender;
import com.hbm_m.entity.logic.EntityLeopard2;
import com.hbm_m.entity.logic.EntityNasamsLauncher;
import com.hbm_m.entity.logic.EntityNasamsRadar;
import com.hbm_m.entity.logic.EntityRadarCommand;
import com.hbm_m.entity.logic.EntitySu47;
import com.hbm_m.entity.missile.MissileAmraamEntity;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.entity.vehicle.SamVehicle;
import com.hbm_m.entity.vehicle.VehicleEntity;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.item.ModItems;
import com.hbm_m.platform.StackNbt;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Die Fahrzeuge auf VehicleEntity: Fahren, Fliegen, Verbrauch, Waffen und Luftabwehr. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class VehicleGameTest {

    private VehicleGameTest() {
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static Player makePlayer(GameTestHelper helper) {
        //? if < 1.21.1 {
        return helper.makeMockPlayer();
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    private static <T extends VehicleEntity> T spawn(GameTestHelper helper, EntityType<T> type, double height, double aside) {
        T vehicle = type.create(helper.getLevel());
        check(vehicle != null, "laesst sich nicht erzeugen");
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        vehicle.moveTo(pos.getX() + 0.5D + aside, pos.getY() + height, pos.getZ() + 0.5D, 0.0F, 0.0F);
        vehicle.setFuel(vehicle.fuelCapacity());
        helper.getLevel().addFreshEntity(vehicle);
        return vehicle;
    }

    private static HbmPlayerProps board(GameTestHelper helper, VehicleEntity vehicle, Player driver) {
        driver.moveTo(vehicle.getX(), vehicle.getY(), vehicle.getZ(), 0.0F, 0.0F);
        check(driver.startRiding(vehicle), "Einsteigen geht nicht");
        return HbmPlayerProps.get(driver);
    }

    private static void load(VehicleEntity vehicle, int weapon, Item ammo, int count) {
        ItemStack stack = new ItemStack(ammo, count);
        int slot = vehicle.firstSlot(weapon);
        check(vehicle.accepts(slot, stack), "Munition " + ammo + " passt nicht in Waffe " + weapon);
        vehicle.getInventory().setStackInSlot(slot, stack);
    }

    /** Gegenstand, Rezept und Speichern jedes Fahrzeugs. */
    @GameTest(template = "empty3x3x3", batch = "vehicle_basics")
    public static void everyVehicleSavesAndHasARecipe(GameTestHelper helper) {
        List<EntityType<? extends VehicleEntity>> types = List.of(ModEntities.AH64.get(), ModEntities.SU47.get(),
                ModEntities.LEOPARD_2A8.get(), ModEntities.NASAMS3_RADAR.get(), ModEntities.NASAMS3_LAUNCHER.get(),
                ModEntities.DESERT_DEFENDER.get(), ModEntities.MOBILE_RADAR_COMMAND_VEHICLE.get());
        for (EntityType<? extends VehicleEntity> type : types) {
            ResourceLocation id = EntityType.getKey(type);
            check(helper.getLevel().getRecipeManager().byKey(id).isPresent(), "kein Rezept fuer " + id);
            VehicleEntity vehicle = type.create(helper.getLevel());
            check(vehicle.slotCount() <= 14, id + " hat zu viele Plaetze fuers GUI");
            check(!vehicle.hasFuel(), id + " ist neu schon betankt");
            vehicle.setFuel(1234);
            CompoundTag tag = vehicle.saveVehicle();
            VehicleEntity copy = type.create(helper.getLevel());
            copy.loadVehicle(tag);
            check(copy.getFuel() == 1234, id + " verliert beim Speichern Treibstoff: " + copy.getFuel());
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "vehicle_tank", timeoutTicks = 300)
    public static void tankDrivesTurnsAndFires(GameTestHelper helper) {
        BlockPos track = TestTrack.lay(helper);
        EntityLeopard2 tank = spawn(helper, ModEntities.LEOPARD_2A8.get(), 0.0D, 0.0D);
        tank.moveTo(track.getX() + 0.5D, track.getY(), track.getZ() + 0.5D, 0.0F, 0.0F);
        load(tank, 0, ModItems.AMMO_SHELL.get(), 4);
        Player driver = makePlayer(helper);
        HbmPlayerProps keys = board(helper, tank, driver);
        Vec3 from = tank.position();
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> keys.setKeyPressed(EnumKeybind.HELI_FORWARD, true))
                .thenIdle(40)
                .thenExecute(() -> {
                    check(tank.getZ() - from.z > 3.0D, "faehrt nicht: " + tank.position().subtract(from));
                    check(tank.getFuel() < tank.fuelCapacity(), "verbraucht nichts");
                    keys.setKeyPressed(EnumKeybind.HELI_FORWARD, false);
                    keys.setKeyPressed(EnumKeybind.HELI_LEFT, true);
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    check(tank.getYRot() < -10.0F, "dreht nicht nach links: " + tank.getYRot());
                    keys.setKeyPressed(EnumKeybind.HELI_LEFT, false);
                    driver.setYRot(tank.getYRot() + 90.0F);
                    driver.setYHeadRot(driver.getYRot());
                    driver.setXRot(-5.0F);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    check(Math.abs(net.minecraft.util.Mth.degreesDifference(tank.getYRot() + tank.getTurretYaw(1.0F), driver.getYRot())) < 5.0F,
                            "Turm folgt dem Blick nicht: " + tank.getTurretYaw(1.0F) + " Wanne " + tank.getYRot());
                    keys.setKeyPressed(EnumKeybind.GUN_PRIMARY, true);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    keys.setKeyPressed(EnumKeybind.GUN_PRIMARY, false);
                    int left = tank.getInventory().getStackInSlot(tank.firstSlot(0)).getCount();
                    check(left == 3, "Kanone hat nicht genau einmal geschossen, Rest " + left);
                    check(tank.getHealth() == tank.maxHealth(), "Panzer trifft sich selbst: " + tank.getHealth());
                    tank.discard();
                    TestTrack.clear(helper, track);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty3x3x3", batch = "vehicle_heli", timeoutTicks = 500)
    public static void apacheClimbsFliesAndShoots(GameTestHelper helper) {
        EntityAh64 heli = spawn(helper, ModEntities.AH64.get(), 0.0D, 0.0D);
        load(heli, 0, ModItems.AMMO_DGK.get(), 1);
        Player pilot = makePlayer(helper);
        HbmPlayerProps keys = board(helper, heli, pilot);
        Vec3 from = heli.position();
        keys.setKeyPressed(EnumKeybind.HELI_UP, true);
        helper.startSequence()
                .thenWaitUntil(() -> check(heli.getY() - from.y > 15.0D, "steigt nicht: " + (heli.getY() - from.y)
                        + " Rotor " + heli.getPower()))
                .thenExecute(() -> {
                    keys.setKeyPressed(EnumKeybind.HELI_UP, false);
                    keys.setKeyPressed(EnumKeybind.HELI_FORWARD, true);
                    keys.setKeyPressed(EnumKeybind.GUN_PRIMARY, true);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    check(heli.getZ() - from.z > 4.0D, "fliegt nicht vorwaerts: " + heli.position().subtract(from));
                    check(heli.getY() - from.y > 8.0D, "faellt im Vorwaertsflug: " + (heli.getY() - from.y));
                    check(heli.getFuel() < heli.fuelCapacity(), "verbraucht nichts");
                    check(heli.getAmmo(0) > 0 && heli.getAmmo(0) < 100, "Kanone schiesst nicht: " + heli.getAmmo(0));
                    check(heli.getHealth() == heli.maxHealth(), "nimmt beim Fliegen Schaden: " + heli.getHealth());
                    heli.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "empty3x3x3", batch = "vehicle_jet", timeoutTicks = 400)
    public static void berkutRollsAndKeepsFlying(GameTestHelper helper) {
        EntitySu47 jet = spawn(helper, ModEntities.SU47.get(), 0.0D, 0.0D);
        Player pilot = makePlayer(helper);
        HbmPlayerProps keys = board(helper, jet, pilot);
        Vec3 from = jet.position();
        keys.setKeyPressed(EnumKeybind.HELI_FORWARD, true);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    check(jet.getZ() - from.z > 3.0D, "rollt nicht an: " + jet.position().subtract(from));
                    check(jet.onGround(), "hebt schon im Stand ab");
                    check(jet.getFuel() < jet.fuelCapacity(), "verbraucht nichts");
                    // Den Rest der Startbahn gibt es in der Testwelt nicht, also weiter in der Luft.
                    jet.moveTo(from.x, from.y + 80.0D, from.z, 0.0F, 0.0F);
                    keys.setKeyPressed(EnumKeybind.HELI_UP, true);
                    pilot.setXRot(60.0F);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    check(jet.isAfterburning(), "Nachbrenner zuendet nicht, Schub " + jet.getPower());
                    check(jet.getAirSpeed() > 0.6F, "wird in der Luft nicht schnell: " + jet.getAirSpeed());
                    check(jet.getGearRetraction() > 0.0F, "Fahrwerk bleibt draussen");
                    check(jet.getHealth() == jet.maxHealth(), "nimmt beim Fliegen Schaden: " + jet.getHealth());
                    jet.discard();
                })
                .thenSucceed();
    }

    /** Das Radar fuehrt den Werfer, der die anfliegende Rakete abfaengt. */
    @GameTest(template = "empty3x3x3", batch = "vehicle_nasams", timeoutTicks = 900)
    public static void nasamsInterceptsWithRadarLink(GameTestHelper helper) {
        EntityNasamsRadar radar = spawn(helper, ModEntities.NASAMS3_RADAR.get(), 0.0D, 12.0D);
        EntityNasamsLauncher launcher = spawn(helper, ModEntities.NASAMS3_LAUNCHER.get(), 0.0D, 0.0D);
        radar.setDeployed(true);
        intercept(helper, launcher, true, radar);
    }

    /** Das Kommandofahrzeug hat Radar und Raketen an Bord. */
    @GameTest(template = "empty3x3x3", batch = "vehicle_command", timeoutTicks = 900)
    public static void radarCommandDefendsItself(GameTestHelper helper) {
        EntityRadarCommand command = spawn(helper, ModEntities.MOBILE_RADAR_COMMAND_VEHICLE.get(), 0.0D, 0.0D);
        intercept(helper, command, false, command);
    }

    private static void intercept(GameTestHelper helper, SamVehicle launcher, boolean turns, VehicleEntity radar) {
        load(launcher, 0, ModItems.MISSILE_AMRAAM.get(), 1);
        launcher.getInventory().setStackInSlot(launcher.firstSlot(0) + 1, new ItemStack(ModItems.MISSILE_AMRAAM.get()));
        launcher.setDeployed(true);
        MissileBaseEntity[] enemy = new MissileBaseEntity[1];
        AABB sky = new AABB(launcher.blockPosition()).inflate(400.0D);
        helper.startSequence()
                .thenWaitUntil(() -> check(launcher.isReady(), "wird nicht fertig aufgebaut"))
                .thenExecute(() -> {
                    check(launcher.getFuel() > 0 && radar.getFuel() > 0, "Generator ohne Treibstoff");
                    enemy[0] = com.hbm_m.blockentity.machines.LaunchPadBaseBlockEntity.createMissile(helper.getLevel(),
                            ModItems.MISSILE_TOPOL.get());
                    check(enemy[0] != null, "keine Zielrakete");
                    // Startet neben dem Werfer und zielt auf ihn, gilt also vom Start an als Bedrohung.
                    enemy[0].initLaunch(launcher.getX() + 40.0D, launcher.getY() + 120.0D, launcher.getZ(),
                            (int) launcher.getX(), (int) launcher.getZ());
                    helper.getLevel().addFreshEntity(enemy[0]);
                })
                .thenWaitUntil(() -> check(launcher.getInventory().getStackInSlot(launcher.firstSlot(0)).isEmpty(),
                        "schiesst nicht: " + launcher.statusLine() + ", Werfer " + launcher.getLauncherYaw() + ", Ziel "
                                + enemy[0].position() + " weg=" + enemy[0].isRemoved()))
                .thenExecute(() -> check(!turns || Math.abs(launcher.getLauncherYaw() + 90.0F) < 15.0F,
                        "Werfer zeigt nicht zum Ziel: " + launcher.getLauncherYaw()))
                .thenWaitUntil(() -> check(enemy[0].isRemoved(), "Ziel fliegt noch: " + enemy[0].position()))
                .thenExecute(() -> {
                    for (Entity left : helper.getLevel().getEntitiesOfClass(MissileAmraamEntity.class, sky)) {
                        left.discard();
                    }
                    check(!launcher.isRemoved() && launcher.getHealth() == launcher.maxHealth(), "Werfer beschaedigt: " + launcher.getHealth());
                    radar.discard();
                    launcher.discard();
                })
                .thenSucceed();
    }

    /** Startet nur aufgebaut und mit Ziel, und zwar aus dem stehenden Rohr. */
    @GameTest(template = "empty3x3x3", batch = "vehicle_desert", timeoutTicks = 400)
    public static void desertDefenderLaunchesAtTheDesignator(GameTestHelper helper) {
        EntityDesertDefender truck = spawn(helper, ModEntities.DESERT_DEFENDER.get(), 0.0D, 0.0D);
        load(truck, 0, ModItems.MISSILE_9M723.get(), 1);
        Player player = makePlayer(helper);
        player.moveTo(truck.getX(), truck.getY(), truck.getZ(), 0.0F, 0.0F);
        check(!truck.launch(helper.getLevel(), player), "startet in Fahrstellung");
        truck.setDeployed(true);
        helper.startSequence()
                .thenWaitUntil(() -> check(truck.isReady(), "wird nicht fertig aufgebaut"))
                .thenExecute(() -> {
                    check(!truck.launch(helper.getLevel(), player), "startet ohne Ziel");
                    ItemStack designator = new ItemStack(ModItems.DESIGNATOR.get());
                    StackNbt.putInt(designator, "xCoord", truck.getBlockX() + 3000);
                    StackNbt.putInt(designator, "zCoord", truck.getBlockZ());
                    check(truck.accepts(truck.firstSlot(1), designator), "Designator passt nicht hinein");
                    truck.getInventory().setStackInSlot(truck.firstSlot(1), designator);
                    check(truck.launch(helper.getLevel(), player), "startet nicht");
                    List<MissileBaseEntity> flying = helper.getLevel().getEntitiesOfClass(MissileBaseEntity.class,
                            truck.getBoundingBox().inflate(20.0D));
                    check(flying.size() == 1, "statt einer Rakete fliegen " + flying.size());
                    check(flying.get(0).getImpactX() == truck.getBlockX() + 3000, "falsches Ziel " + flying.get(0).getImpactX());
                    check(flying.get(0).getY() > truck.getY() + 8.0D, "startet nicht aus der Rohrmuendung");
                    check(truck.getInventory().getStackInSlot(truck.firstSlot(0)).isEmpty(), "Rakete nicht verbraucht");
                    check(!truck.getInventory().getStackInSlot(truck.firstSlot(1)).isEmpty(), "Designator verbraucht");
                    flying.get(0).discard();
                    truck.discard();
                })
                .thenSucceed();
    }
}

package com.hbm_m.test;

import java.util.List;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.LaunchPadBaseBlockEntity;
import com.hbm_m.blockentity.machines.TopolLaunchPadBlockEntity;
import com.hbm_m.entity.logic.EntityTopol;
import com.hbm_m.entity.missile.MissileTopolEntity;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.missile.MissileItem;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Kaltstart der Topol-M: Die Rakete entsteht erst bei der Zuendung und dort, wo der Auswurf endet. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class TopolLaunchGameTest {

    private TopolLaunchGameTest() {
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static List<MissileTopolEntity> missiles(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getEntitiesOfClass(MissileTopolEntity.class,
                new AABB(pos).inflate(20.0D, 0.0D, 20.0D).expandTowards(0.0D, 120.0D, 0.0D));
    }

    private static void supply(TopolLaunchPadBlockEntity be) {
        be.getInventory().setStackInSlot(LaunchPadBaseBlockEntity.SLOT_MISSILE, new ItemStack(ModItems.MISSILE_TOPOL.get()));
        be.setEnergyStored(be.getMaxEnergyStored());
        int cap = ((MissileItem) ModItems.MISSILE_TOPOL.get()).fuelCap;
        be.getTanks()[0].setFluid(ModFluids.KEROSENE_REFORM.getSource(), cap);
        be.getTanks()[1].setFluid(ModFluids.OXYGEN.getSource(), cap);
    }

    private static Player makePlayer(GameTestHelper helper) {
        //? if < 1.21.1 {
        return helper.makeMockPlayer();
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    private static TopolLaunchPadBlockEntity launcherAt(GameTestHelper helper, BlockPos pos) {
        check(helper.getLevel().getBlockEntity(pos) instanceof TopolLaunchPadBlockEntity, "keine Werfer-Blockentitaet bei " + pos);
        return (TopolLaunchPadBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static void clear(GameTestHelper helper, BlockPos pos) {
        launcherAt(helper, pos).getInventory().setStackInSlot(LaunchPadBaseBlockEntity.SLOT_MISSILE, ItemStack.EMPTY);
        helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Werfer wird Fahrzeug, faehrt eine Kurve, wird wieder Werfer. Rakete, Energie und Tanks muessen mitfahren. */
    @GameTest(template = "empty3x3x3", batch = "topol_drive", timeoutTicks = 500)
    public static void drivesAndKeepsItsLoad(GameTestHelper helper) {
        BlockPos start = TestTrack.lay(helper, TestTrack.TOPOL_DRIVE);
        helper.getLevel().setBlock(start, ModBlocks.TOPOL_LAUNCH_PAD.get().defaultBlockState(), Block.UPDATE_ALL);
        TopolLaunchPadBlockEntity be = launcherAt(helper, start);
        supply(be);
        long energy = be.getEnergyStored();
        int fuel = be.getTanks()[0].getFill();
        check(fuel > 0, "Tank nicht gefuellt");

        EntityTopol vehicle = EntityTopol.packUp(helper.getLevel(), start, be);
        check(vehicle != null, "Werfer laesst sich nicht fahrbereit machen");
        check(helper.getLevel().getBlockState(start).isAir(), "Werferblock steht noch");
        check(helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(start).inflate(15.0D)).isEmpty(), "Inhalt herausgefallen");
        check(vehicle.isLoaded(), "Rakete fehlt im Fahrzeug");
        check(vehicle.getParts().length == 4 && vehicle.getParts()[3].getId() == vehicle.getId() + 4, "Teile falsch nummeriert");

        // Ein neues Fahrzeug hat einen leeren Tank. Ein Dieselkanister im Tankfach muss ihn fuellen.
        check(!vehicle.hasFuel(), "neues Fahrzeug ist schon betankt");
        ItemStack canister = com.hbm_m.item.liquids.ItemFluidTank.make(com.hbm_m.item.ModItems.CANISTER_FULL.get(), vehicle.fuelType(), 4);
        vehicle.getInventory().setStackInSlot(EntityTopol.SLOT_FUEL_IN, canister);
        int[] tanked = new int[1];

        Player driver = makePlayer(helper);
        driver.moveTo(vehicle.getX(), vehicle.getY(), vehicle.getZ(), 0.0F, 0.0F);
        check(driver.startRiding(vehicle), "Einsteigen geht nicht");
        HbmPlayerProps keys = HbmPlayerProps.get(driver);
        Vec3 from = vehicle.position();
        float yaw = vehicle.getYRot();

        helper.startSequence()
                .thenWaitUntil(() -> TestTrack.awaitTicking(helper, start))
                .thenIdle(10)
                .thenExecute(() -> {
                    tanked[0] = vehicle.getFuel();
                    check(tanked[0] >= 2000, "Kanister nicht in den Tank geleert: " + tanked[0]);
                    keys.setKeyPressed(EnumKeybind.HELI_FORWARD, true);
                })
                .thenIdle(50)
                .thenExecute(() -> {
                    check(vehicle.getFuel() < tanked[0], "Fahren verbraucht keinen Treibstoff");
                    Vec3 way = vehicle.position().subtract(from);
                    check(way.z > 3.0D, "faehrt nicht zur Kabine hin, Weg " + way + " Tempo " + vehicle.getDriveSpeed());
                    check(!vehicle.deploy(helper.getLevel(), null), "laesst sich in voller Fahrt abstellen");
                    keys.setKeyPressed(EnumKeybind.HELI_LEFT, true);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    check(vehicle.getYRot() < yaw - 3.0F, "lenkt nicht nach links: " + yaw + " -> " + vehicle.getYRot());
                    keys.setKeyPressed(EnumKeybind.HELI_LEFT, false);
                    keys.setKeyPressed(EnumKeybind.HELI_FORWARD, false);
                    keys.setKeyPressed(EnumKeybind.HELI_BACK, true);
                })
                .thenWaitUntil(() -> check(vehicle.getDriveSpeed() <= 0.01F, "bremst nicht"))
                .thenExecute(() -> keys.setKeyPressed(EnumKeybind.HELI_BACK, false))
                .thenIdle(60)
                .thenExecute(() -> {
                    BlockPos stop = vehicle.blockPosition();
                    int diesel = vehicle.getFuel();
                    check(vehicle.deploy(helper.getLevel(), null), "laesst sich nicht abstellen bei " + vehicle.position());
                    check(vehicle.isRemoved() && driver.getVehicle() == null, "Fahrzeug oder Fahrer haengt noch");
                    TopolLaunchPadBlockEntity placed = launcherAt(helper, stop);
                    check(placed.isMissileValid(), "Rakete unterwegs verloren");
                    check(placed.getEnergyStored() == energy, "Energie " + placed.getEnergyStored() + " statt " + energy);
                    check(placed.getTanks()[0].getFill() == fuel, "Tank " + placed.getTanks()[0].getFill() + " statt " + fuel);
                    check(placed.hasFuel(), "nach der Fahrt nicht startklar");
                    EntityTopol again = EntityTopol.packUp(helper.getLevel(), stop, placed);
                    check(again != null && again.getFuel() == diesel, "Fahrtank nach dem Abstellen verloren");
                    again.discard();
                    TestTrack.clear(helper, start);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty3x3x3", batch = "topol_launch", timeoutTicks = 700)
    public static void coldLaunchIgnitesAboveTheTube(GameTestHelper helper) {
        // Der Wurf muss an den Uebergaengen stetig sein, sonst springt die gezeichnete Rakete.
        for (int t = 1; t <= TopolLaunchPadBlockEntity.EJECT_TICKS; t++) {
            double step = TopolLaunchPadBlockEntity.ejectTailOffset(t) - TopolLaunchPadBlockEntity.ejectTailOffset(t - 1);
            check(step >= 0.0D && step < 1.05D, "Sprung im Auswurf bei Tick " + t + ": " + step);
        }

        BlockPos pos = TestTrack.lay(helper, TestTrack.TOPOL_LAUNCH);
        helper.getLevel().setBlock(pos, ModBlocks.TOPOL_LAUNCH_PAD.get().defaultBlockState(), Block.UPDATE_ALL);
        check(helper.getLevel().getBlockEntity(pos) instanceof TopolLaunchPadBlockEntity, "keine Werfer-Blockentitaet");
        TopolLaunchPadBlockEntity be = (TopolLaunchPadBlockEntity) helper.getLevel().getBlockEntity(pos);
        supply(be);

        double ignition = pos.getY() + TopolLaunchPadBlockEntity.PIVOT_HEIGHT - TopolLaunchPadBlockEntity.HINGE_OFFSET
                + TopolLaunchPadBlockEntity.ejectTailOffset(TopolLaunchPadBlockEntity.EJECT_TICKS);

        helper.startSequence()
                .thenWaitUntil(() -> TestTrack.awaitTicking(helper, pos))
                .thenWaitUntil(() -> check(be.launchToCoordinate(pos.getX() + 2000, pos.getZ()), "Start nicht angenommen: gueltig=" + be.isMissileValid()
                        + " treibstoff=" + be.hasFuel()))
                .thenWaitUntil(() -> check(be.getEjectTicks(1.0F) >= 0.0F, "Auswurf beginnt nicht"))
                .thenExecute(() -> {
                    check(be.isCapOff(), "Deckel ist beim Auswurf noch zu");
                    check(missiles(helper, pos).isEmpty(), "Rakete schon vor der Zuendung in der Welt");
                })
                .thenIdle(TopolLaunchPadBlockEntity.EJECT_TICKS - 10)
                .thenExecute(() -> check(missiles(helper, pos).isEmpty(), "Rakete vor der Zuendung in der Welt"))
                .thenWaitUntil(() -> check(!missiles(helper, pos).isEmpty(), "keine Rakete nach der Zuendung: Auswurf "
                        + be.getEjectTicks(1.0F) + " geladen=" + be.isMissileValid() + " startklar=" + be.canLaunch()))
                .thenExecute(() -> {
                    MissileTopolEntity missile = missiles(helper, pos).get(0);
                    double y = missile.getY();
                    missile.discard();
                    check(Math.abs(y - ignition) < 2.0D, "Zuendung auf " + y + " statt " + ignition);
                    check(be.getInventory().getStackInSlot(LaunchPadBaseBlockEntity.SLOT_MISSILE).isEmpty(), "Rakete nicht verbraucht");
                    be.getInventory().setStackInSlot(LaunchPadBaseBlockEntity.SLOT_MISSILE, new ItemStack(ModItems.MISSILE_TOPOL.get()));
                })
                .thenExecuteAfter(5, () -> check(be.isCapOff(), "Deckel schliesst schon am stehenden Behaelter"))
                .thenWaitUntil(() -> check(!be.isCapOff(), "Deckel fehlt nach dem Nachladen"))
                .thenExecute(() -> {
                    be.getInventory().setStackInSlot(LaunchPadBaseBlockEntity.SLOT_MISSILE, ItemStack.EMPTY);
                    helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    TestTrack.clear(helper, pos);
                })
                .thenSucceed();
    }
}

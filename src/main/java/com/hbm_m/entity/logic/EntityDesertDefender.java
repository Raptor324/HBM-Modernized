package com.hbm_m.entity.logic;

import java.util.List;

import com.hbm_m.api.item.IDesignatorItem;
import com.hbm_m.blockentity.machines.LaunchPadBaseBlockEntity;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.entity.vehicle.Gunnery;
import com.hbm_m.entity.vehicle.MountedVehicle;
import com.hbm_m.explosion.MissileWarheadEffects;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Desert Defender: schwerer 8x8-Lastwagen mit zwei Startrohren fuer ballistische Raketen.
 *
 * <p>Die Rohre liegen zum Fahren auf dem Dach und richten sich in Stellung auf. Das Ziel kommt aus einem Designator im
 * Laderaum. Gestartet wird im GUI oder mit der linken Waffentaste.
 */
public class EntityDesertDefender extends MountedVehicle {

    /** Hier klappen die Rohre nach vorn aufs Dach, dabei rutschen sie etwas nach hinten. */
    public static final double HINGE_Y = 3.35D;
    public static final double HINGE_Z = -4.2D;
    public static final double STOW_SHIFT = -1.0D;
    public static final float STOW_ANGLE = 86.0F;

    private static final String ACTION_LAUNCH = "gui.hbm_m.vehicle.launch";
    private static final byte EVENT_LAUNCH = 60;
    private static final Vec3 TUBE = new Vec3(0.77D, 9.6D, -4.6D);
    private static final int LAUNCH_INTERVAL = 60;

    private static final Chassis CHASSIS = new Chassis(0.97D, 0.22D, 0.006D, 0.025D, 26.0F, 1.8F, 6.2D, false,
            new double[] {-5.0D, -2.6D, 2.6D, 5.0D}, 1.6D, 3.6D, 4.2D, 1.3D, 1.0F, 0.05D, 0.9D);
    private static final double[] PART_OFFSETS = {-4.3D, 4.3D};
    private static final Vec3 SEAT = new Vec3(0.75D, 1.1D, 4.6D);
    private static final Vec3 EXHAUST = new Vec3(-1.5D, 2.9D, 1.9D);

    private int launchCooldown;
    private boolean leftTube;
    private boolean launchKeyHeld = true;

    public EntityDesertDefender(EntityType<? extends EntityDesertDefender> type, Level level) {
        super(type, level);
    }

    @Override
    protected List<Weapon> createWeapons() {
        return List.of(new Weapon("9M723", List.of(ModItems.MISSILE_9M723.get(), ModItems.MISSILE_9M723_BUSTER.get()), 1, 2),
                new Weapon("DESIGNATOR", List.of(ModItems.DESIGNATOR.get(), ModItems.DESIGNATOR_RANGE.get(),
                        ModItems.DESIGNATOR_MANUAL.get()), 1, 1));
    }

    @Override public float maxHealth() { return 300.0F; }
    @Override public Fluid fuelType() { return ModFluids.DIESEL.getSource(); }
    @Override public int fuelCapacity() { return 16_000; }
    @Override protected Chassis chassis() { return CHASSIS; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partHeight() { return 3.4F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected Vec3 exhaustPipe() { return EXHAUST; }
    @Override protected String controlsKey() { return "entity.hbm_m.desert_defender.controls"; }
    @Override public float cameraDistance() { return 13.0F; }
    @Override protected int deployTicks() { return 140; }

    @Override
    public String statusLine() { return isReady() ? "READY" : isDeployed() ? "ERECTING" : "TRAVEL"; }

    @Override
    public List<String> actions() { return List.of(super.actions().get(0), ACTION_LAUNCH); }

    @Override
    public void action(int id, ServerPlayer player) {
        if (id == 1 && level() instanceof ServerLevel server) {
            launch(server, player);
        } else {
            super.action(id, player);
        }
    }

    @Override
    protected void serverTick(ServerLevel server) {
        super.serverTick(server);
        this.launchCooldown = Math.max(0, this.launchCooldown - 1);
        Player driver = getDriver();
        boolean held = driver != null && HbmPlayerProps.get(driver).getKeyPressed(EnumKeybind.GUN_PRIMARY);
        if (held && !this.launchKeyHeld) {
            launch(server, driver);
        }
        this.launchKeyHeld = held;
    }

    @Override
    protected void operate(ServerLevel server) {
        // Schiesst nur auf Befehl.
    }

    /** Startet die naechste Rakete auf das Ziel im Designator. Liefert, ob sie unterwegs ist. */
    public boolean launch(ServerLevel server, Player player) {
        if (!isReady()) {
            return refuse(player, "message.hbm_m.vehicle.not_ready");
        }
        if (this.launchCooldown > 0) {
            return false;
        }
        ItemStack designator = getInventory().getStackInSlot(firstSlot(1));
        int x = getBlockX();
        int y = getBlockY();
        int z = getBlockZ();
        if (!(designator.getItem() instanceof IDesignatorItem target) || !target.isReady(server, designator, x, y, z)) {
            return refuse(player, "message.hbm_m.vehicle.no_target");
        }
        Vec3 goal = target.getCoords(server, designator, x, y, z);
        Item item = takeRound(0);
        MissileBaseEntity missile = item == null ? null : LaunchPadBaseBlockEntity.createMissile(server, item);
        if (missile == null) {
            return refuse(player, "message.hbm_m.vehicle.no_missile");
        }
        this.launchCooldown = LAUNCH_INTERVAL;
        this.leftTube = !this.leftTube;
        Vec3 mouth = onBody(this.leftTube ? TUBE.x : -TUBE.x, TUBE.y, TUBE.z);
        missile.initLaunch(mouth.x, mouth.y, mouth.z, (int) Math.floor(goal.x), (int) Math.floor(goal.z));
        missile.setLauncherOwner(getOwner() != null ? getOwner() : player.getUUID());
        missile.setLaunchFacing(getDirection());
        server.addFreshEntity(missile);
        MissileWarheadEffects.spawnLaunchSmoke(server, mouth.x, mouth.y, mouth.z);
        server.broadcastEntityEvent(this, EVENT_LAUNCH);
        playSound(server, mouth, "hbm:weapon.missileTakeOff", 15.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.hbm_m.vehicle.launched"), true);
        return true;
    }

    private static boolean refuse(Player player, String message) {
        player.displayClientMessage(Component.translatable(message), true);
        return false;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_LAUNCH) {
            Gunnery.backblast(level(), onBody(0.0D, 1.0D, -6.3D), new Vec3(0.0D, 0.6D, 0.0D), 40);
        } else {
            super.handleEntityEvent(id);
        }
    }
}

package com.hbm_m.entity.logic;

import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.TopolLaunchPadBlock;
import com.hbm_m.blockentity.machines.TopolLaunchPadBlockEntity;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.vehicle.GroundVehicle;
import com.hbm_m.entity.vehicle.VehicleEntity;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.platform.BlockHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Topol-M auf der Strasse: der MZKT-79221 mit liegendem Startbehaelter.
 *
 * <p><b>Zwei Zustaende.</b> Gestartet wird aus dem Block {@link TopolLaunchPadBlock}, gefahren wird als diese
 * Entity. Beim Wechsel wandert der gespeicherte Stand des Werfers (Rakete, Batterie, Tanks, Energie, Besitzer)
 * unveraendert mit, und der Werfer hebt umgekehrt Fahrtank und Schaden des Fahrzeugs auf. Abgestellt wird im GUI oder
 * mit der rechten Waffentaste.
 *
 * <p><b>Fahren.</b> Die vorderen und hinteren drei Achsen lenken gegenlaeufig, die beiden mittleren sind starr. Der
 * Wendekreis liegt damit bei 18 m Halbmesser wie beim Vorbild.
 */
public class EntityTopol extends GroundVehicle {

    /** Laenge der Achsen im Fahrzeugraum von hinten nach vorn, aus dem Modell gemessen. +Z ist vorn. */
    public static final double[] AXLES = {-8.145D, -6.165D, -4.245D, -2.285D, -0.21D, 1.605D, 4.1D, 5.91D};
    public static final double WHEEL_RADIUS = 0.976D;
    /** Um diesen Punkt dreht das Fahrzeug: die Mitte zwischen den beiden starren Achsen. */
    private static final double STEER_CENTER = -1.25D;
    private static final double WHEELBASE = AXLES[AXLES.length - 1] - STEER_CENTER;

    /** Schluessel, unter dem der Werferblock Tank und Schaden des Fahrzeugs aufhebt. */
    public static final String VEHICLE_TAG = "vehicle";

    private static final EntityDataAccessor<Boolean> CAP_OFF = SynchedEntityData.defineId(EntityTopol.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LOADED = SynchedEntityData.defineId(EntityTopol.class, EntityDataSerializers.BOOLEAN);

    /**
     * 45 km/h vorwaerts wie beim Vorbild, 11 km/h rueckwaerts. Der Tank reicht bei voller Fahrt fuer etwa 13 Minuten
     * und knapp 10 km.
     */
    private static final Chassis CHASSIS = new Chassis(0.625D, 0.15D, 0.005D, 0.02D, 22.0F, 1.5F, WHEELBASE, false,
            new double[] {-10.5D, -8.5D, -6.0D, -3.5D, 3.5D, 6.0D, 8.5D, 10.3D}, 1.7D, 5.2D, 7.0D, 1.8D, 0.8F, 0.05D, 1.0D);

    private static final double[] PART_OFFSETS = {-8.8D, -4.4D, 4.4D, 8.4D};
    /** Fahrer in der linken Kabine, Augen auf Hoehe der Frontscheibe. */
    private static final Vec3 SEAT = new Vec3(1.5D, 1.0D, 8.9D);
    private static final Vec3 EXHAUST = new Vec3(-2.1D, 3.7D, 6.6D);

    /** Anteil der Standflaeche, der beim Abstellen festen Boden haben muss. */
    private static final double MIN_SUPPORT = 0.8D;

    /** Gespeicherter Stand des Werferblocks, unveraendert durchgereicht. */
    private CompoundTag launcher = new CompoundTag();

    private boolean deployKeyHeld = true;

    public EntityTopol(EntityType<? extends EntityTopol> type, Level level) {
        super(type, level);
    }

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(CAP_OFF, false);
        this.entityData.define(LOADED, false);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CAP_OFF, false);
        builder.define(LOADED, false);
    }
    *///?}

    // -- Steckbrief --------------------------------------------------------------

    @Override public float maxHealth() { return 400.0F; }
    @Override public Fluid fuelType() { return ModFluids.DIESEL.getSource(); }
    @Override public int fuelCapacity() { return 16_000; }
    @Override protected Chassis chassis() { return CHASSIS; }
    @Override protected double[] partOffsets() { return PART_OFFSETS; }
    @Override protected float partHeight() { return 4.4F; }
    @Override protected Vec3 seat() { return SEAT; }
    @Override protected Vec3 exhaustPipe() { return EXHAUST; }
    @Override protected String controlsKey() { return "entity.hbm_m.topol_m.controls"; }
    /** Die Aussenkamera haengt an der Kabine, dahinter liegen noch 20 Bloecke Fahrzeug. */
    @Override public float cameraDistance() { return 16.0F; }
    @Override public String statusLine() { return isLoaded() ? "RT-2PM2 1/1" : "RT-2PM2 0/1"; }
    @Override public List<String> actions() { return List.of("gui.hbm_m.vehicle.deploy"); }

    @Override
    public void action(int id, ServerPlayer player) {
        if (level() instanceof ServerLevel server) {
            deploy(server, player);
        }
    }

    public boolean isCapOff() { return this.entityData.get(CAP_OFF); }
    public boolean isLoaded() { return this.entityData.get(LOADED); }

    /** Drehung der Raeder in Grad. */
    public float getWheelAngle(float partialTick) { return (float) Math.toDegrees(getTravel(partialTick) / WHEEL_RADIUS); }

    /** Einschlag einer Achse in Grad, wenn die vorderste um {@code steer} Grad einschlaegt. */
    public static float axleSteer(int axle, float steer) {
        if (axle == 3 || axle == 4) {
            return 0.0F;
        }
        return (float) Math.toDegrees(Math.atan(Math.tan(Math.toRadians(steer)) * (AXLES[axle] - STEER_CENTER) / WHEELBASE));
    }

    // -- Takt --------------------------------------------------------------------

    @Override
    protected void serverTick(ServerLevel server) {
        Player driver = getDriver();
        if (driver != null) {
            boolean held = HbmPlayerProps.get(driver).getKeyPressed(EnumKeybind.GUN_SECONDARY);
            boolean pressed = held && !this.deployKeyHeld;
            this.deployKeyHeld = held;
            if (pressed && deploy(server, driver)) {
                return;
            }
        }
        super.serverTick(server);
    }

    @Override
    protected void onBoarded(Player player) {
        // Der Rechtsklick zum Einsteigen ist oft auch die Abstelltaste.
        this.deployKeyHeld = true;
    }

    // -- Wechsel zwischen Fahrzeug und Werfer ------------------------------------

    /**
     * Macht aus einem abgestellten Werfer ein Fahrzeug.
     *
     * @return das Fahrzeug oder {@code null}, wenn der Werfer gerade arbeitet
     */
    @Nullable
    public static EntityTopol packUp(ServerLevel server, BlockPos pos, TopolLaunchPadBlockEntity be) {
        BlockState state = server.getBlockState(pos);
        if (!be.isStowed() || !(state.getBlock() instanceof TopolLaunchPadBlock)) {
            return null;
        }
        EntityTopol vehicle = ModEntities.TOPOL_M.get().create(server);
        if (vehicle == null) {
            return null;
        }
        CompoundTag data = BlockHooks.saveWithoutMetadata(be);
        vehicle.setLauncher(data, be.isMissileValid());
        vehicle.loadVehicle(data.getCompound(VEHICLE_TAG));
        // Das Modell schaut bei "Norden" mit der Kabine nach Sueden.
        float yaw = state.getValue(TopolLaunchPadBlock.FACING).getOpposite().toYRot();
        vehicle.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, yaw, 0.0F);

        // Der Inhalt faehrt mit, der Block darf ihn beim Abbau nicht noch einmal auswerfen.
        for (int slot = 0; slot < be.getInventory().getSlots(); slot++) {
            be.getInventory().setStackInSlot(slot, ItemStack.EMPTY);
        }
        server.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        vehicle.placeParts();
        server.addFreshEntity(vehicle);
        server.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 2.0F, 0.6F);
        return vehicle;
    }

    private void setLauncher(CompoundTag data, boolean loaded) {
        this.launcher = data;
        this.entityData.set(CAP_OFF, data.getBoolean("erector_cap_off"));
        this.entityData.set(LOADED, loaded);
    }

    /** Stellt das Fahrzeug als startbereiten Werfer ab, in der naechsten der vier Himmelsrichtungen. */
    public boolean deploy(ServerLevel server, @Nullable Player player) {
        if (Math.abs(speed()) > 0.02D || !onGround()) {
            return refuse(player, "message.hbm_m.topol.moving");
        }
        TopolLaunchPadBlock block = (TopolLaunchPadBlock) ModBlocks.TOPOL_LAUNCH_PAD.get();
        Direction facing = Direction.fromYRot(getYRot()).getOpposite();
        BlockPos pos = BlockPos.containing(getX(), getY() + 0.4D, getZ());
        if (!block.getStructureHelper().checkPlacementQuiet(server, pos, facing)) {
            return refuse(player, "message.hbm_m.topol.no_space");
        }
        if (support(server, pos, facing) < MIN_SUPPORT) {
            return refuse(player, "message.hbm_m.topol.uneven");
        }

        // Kanister aus dem Tankfach zurueckgeben: Der Werfer hebt Werte auf, aber keine Gegenstaende des Fahrzeugs.
        for (int slot = 0; slot < getInventory().getSlots(); slot++) {
            ItemStack stack = getInventory().getStackInSlot(slot).copy();
            getInventory().setStackInSlot(slot, ItemStack.EMPTY);
            if (!stack.isEmpty() && (player == null || !player.getInventory().add(stack))) {
                Vec3 door = onBody(3.6D, 1.0D, SEAT.z);
                Containers.dropItemStack(server, door.x, door.y, door.z, stack);
            }
        }
        CompoundTag data = this.launcher.copy();
        data.put(VEHICLE_TAG, saveVehicle());
        ejectPassengers();
        discard();
        BlockState state = block.defaultBlockState().setValue(TopolLaunchPadBlock.FACING, facing);
        server.setBlock(pos, state, Block.UPDATE_ALL);
        if (server.getBlockEntity(pos) instanceof TopolLaunchPadBlockEntity be) {
            BlockHooks.loadFull(be, data);
            be.setChanged();
            server.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
        }
        server.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 2.0F, 0.6F);
        if (player != null) {
            player.displayClientMessage(Component.translatable("message.hbm_m.topol.deployed"), true);
        }
        return true;
    }

    private static boolean refuse(@Nullable Player player, String message) {
        if (player != null) {
            player.displayClientMessage(Component.translatable(message), true);
        }
        return false;
    }

    /** Anteil der 25 x 5 Bloecke grossen Standflaeche mit festem Boden darunter. */
    private static double support(ServerLevel server, BlockPos pos, Direction facing) {
        Direction side = facing.getClockWise();
        int firm = 0;
        int all = 0;
        for (int along = -12; along <= 12; along++) {
            for (int across = -2; across <= 2; across++) {
                BlockPos below = pos.relative(facing, along).relative(side, across).below();
                all++;
                if (!server.getBlockState(below).getCollisionShape(server, below).isEmpty()) {
                    firm++;
                }
            }
        }
        return (double) firm / all;
    }

    /** Ein Werfer ausserhalb der Welt liest den Stand ein, damit auch Rakete und Batterie herausfallen. */
    @Override
    protected void dropContents() {
        super.dropContents();
        if (level() instanceof ServerLevel server) {
            TopolLaunchPadBlockEntity be = new TopolLaunchPadBlockEntity(blockPosition(),
                    ModBlocks.TOPOL_LAUNCH_PAD.get().defaultBlockState());
            be.setLevel(server);
            BlockHooks.loadFull(be, this.launcher);
            for (int slot = 0; slot < be.getInventory().getSlots(); slot++) {
                Containers.dropItemStack(server, getX(), getY() + 1.0D, getZ(), be.getInventory().getStackInSlot(slot));
            }
            setLauncher(new CompoundTag(), false);
        }
    }

    // -- Speichern ---------------------------------------------------------------

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setLauncher(tag.getCompound("launcher"), tag.getBoolean("loaded"));
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("launcher", this.launcher.copy());
        tag.putBoolean("loaded", isLoaded());
    }
}

package com.hbm_m.blockentity.machines;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.item.IDesignatorItem;
import com.hbm_m.api.tile.IControlReceiver;
import com.hbm_m.block.machines.DummyableMachineBlock;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.missile.SoyuzEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.LaunchpadSoyuzMenu;
import com.hbm_m.item.ISatChip;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.special.ItemSoyuz;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 1:1 {@code TileEntityLaunchpadSoyuz}: grosse Soyuz-Startrampe mit Versorgungsturm. 27 Slots (Rakete, Zielgeraet,
 * Satellit, Landemodul, Kerosin rein/raus, Sauerstoff rein/raus, Batterie, 18 Frachtslots), zwei Tanks zu je
 * 128.000 mB (reformiertes Kerosin, Sauerstoff), 10.000 HE pro Tick fuer die Mechanik.
 *
 * <p>Ablauf ({@link SoyuzStatus}): Ist eine Rakete eingelegt, faehrt der Transportwagen auf den Schienen zur Rampe,
 * der Rotor richtet die Rakete auf, die fuenf Turmstreben legen an, dann wird 15 Sekunden betankt. Danach ist sie
 * startbereit; der Startknopf loest einen 30-Sekunden-Countdown aus, bei dem Wagen und Rotor zurueckfahren. Der Start
 * kostet je 100.000 mB und schickt einen {@link SoyuzEntity} los (Satellit oder Fracht zu einem Zielgeraet).</p>
 *
 * <p>Zwoelf Anschluesse fuer Strom und Fluide an den Raendern der Rampe.</p>
 */
public class LaunchpadSoyuzBlockEntity extends BaseMachineBlockEntity implements com.hbm_m.api.fluids.IFluidStandardReceiverMK2, IControlReceiver {

    public static final int SLOT_ROCKET = 0;
    public static final int SLOT_DESIGNATOR = 1;
    public static final int SLOT_SATELLITE = 2;
    public static final int SLOT_LANDER = 3;
    public static final int SLOT_FUEL_IN = 4;
    public static final int SLOT_FUEL_OUT = 5;
    public static final int SLOT_OXIDIZER_IN = 6;
    public static final int SLOT_OXIDIZER_OUT = 7;
    public static final int SLOT_BATTERY = 8;
    public static final int SLOT_CARGO_START = 9;
    public static final int SLOT_COUNT = 27;

    public static final long MAX_POWER = 1_000_000;
    public static final long CONSUMPTION = 10_000;
    public static final int FUEL_PER_LAUNCH = 100_000;

    public static final int INDEX_STRUT1 = 0; // Streben 1-5 am Versorgungsturm
    public static final int INDEX_STRUT2 = 1;
    public static final int INDEX_STRUT3 = 2;
    public static final int INDEX_STRUT4 = 3;
    public static final int INDEX_STRUT5 = 4;
    public static final int INDEX_CARRIAGE = 5; // Transportwagen
    public static final int INDEX_ROTOR = 6;    // Aufrichter
    public static final int INDEX_TILT = 7;     // Wagen kippt nach dem Anschlag am Prellbock

    public float[] positions = new float[8];
    public float[] prevPositions = new float[8];
    public float[] speed = new float[8];
    public float[] target = new float[8];
    public float[] syncPositions = new float[8];

    protected int turnProgress;

    public SoyuzStatus soyuzStatus = SoyuzStatus.ABSENT;
    public ComponentStatus strutStatus = ComponentStatus.RETRACT;
    public ComponentStatus carriageStatus = ComponentStatus.RETRACT;
    public ComponentStatus rotorStatus = ComponentStatus.RETRACT;

    public boolean cargoMode = false;
    public int loadedType = -1;
    public int fuelCountdown = 0;
    public static final int FUEL_DURATION = 15 * 20;

    public static final int COUNTDOWN_DURATION = 600;
    public int countdown;

    public final FluidTank[] tanks = new FluidTank[] {
            new FluidTank(ModFluids.KEROSENE_REFORM.getSource(), 128_000),
            new FluidTank(ModFluids.OXYGEN.getSource(), 128_000)
    };

    /** Client: laufende Schleifentoene (Countdown, Wagen, Rotor), siehe {@code LaunchpadSoyuzClient}. */
    public final Object[] audios = new Object[3];

    public LaunchpadSoyuzBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAUNCHPAD_SOYUZ_BE.get(), pos, state, SLOT_COUNT, MAX_POWER, MAX_POWER);
    }

    public Direction facing() {
        return getBlockState().hasProperty(DummyableMachineBlock.FACING) ? getBlockState().getValue(DummyableMachineBlock.FACING) : Direction.NORTH;
    }

    /** Original {@code getPorts}: zwoelf Anschluesse auf Hoehe +1, je mit der Richtung, in die sie zeigen. */
    private record Port(BlockPos pos, Direction dir) {}

    private Port[] getPorts() {
        Direction dir = facing();
        Direction rot = dir.getClockWise();
        Direction back = dir.getOpposite();
        Direction left = rot.getOpposite();
        BlockPos c = worldPosition.above();
        return new Port[] {
                new Port(c.relative(dir, 2).relative(rot, 1), dir),
                new Port(c.relative(dir, 2).relative(rot, -1), dir),
                new Port(c.relative(dir, 2).relative(rot, -7), dir),
                new Port(c.relative(dir, 2).relative(rot, -9), dir),
                new Port(c.relative(dir, -10).relative(rot, 1), back),
                new Port(c.relative(dir, -10).relative(rot, -1), back),
                new Port(c.relative(dir, -10).relative(rot, -7), back),
                new Port(c.relative(dir, -10).relative(rot, -9), back),
                new Port(c.relative(dir, 1).relative(rot, -10), left),
                new Port(c.relative(dir, -1).relative(rot, -10), left),
                new Port(c.relative(dir, -7).relative(rot, -10), left),
                new Port(c.relative(dir, -9).relative(rot, -10), left),
        };
    }

    /** Mitte der Rampe, auf der die Rakete steht: {@code - dir * 4 - rot * 4}. */
    public Vec3 padCenter() {
        Direction dir = facing();
        Direction rot = dir.getClockWise();
        return new Vec3(worldPosition.getX() + 0.5 - dir.getStepX() * 4 - rot.getStepX() * 4, worldPosition.getY(),
                worldPosition.getZ() + 0.5 - dir.getStepZ() * 4 - rot.getStepZ() * 4);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, LaunchpadSoyuzBlockEntity be) {
        if (level instanceof ServerLevel server) be.serverTick(server);
        else be.clientTick();
    }

    private void serverTick(ServerLevel world) {

        for (Port port : getPorts()) {
            BlockPos con = port.pos().relative(port.dir());
            this.trySubscribe(world, con.getX(), con.getY(), con.getZ(), port.dir());
            this.trySubscribe(tanks[0].getTankType(), world, con, port.dir());
            this.trySubscribe(tanks[1].getTankType(), world, con, port.dir());
        }

        chargeFromBatterySlot(SLOT_BATTERY);

        ItemStack[] slots = new ItemStack[SLOT_COUNT];
        for (int i = 0; i < SLOT_COUNT; i++) slots[i] = inventory.getStackInSlot(i);
        tanks[0].loadTank(SLOT_FUEL_IN, SLOT_FUEL_OUT, slots);
        tanks[1].loadTank(SLOT_OXIDIZER_IN, SLOT_OXIDIZER_OUT, slots);
        for (int i = SLOT_FUEL_IN; i <= SLOT_OXIDIZER_OUT; i++) inventory.setStackInSlot(i, slots[i]);

        if (!hasRocketLoaded()) {
            boolean isMoving = false;
            for (int i = 0; i < positions.length; i++) {
                if (!finishedMoving(i)) {
                    isMoving = true;
                    break;
                }
            }
            // stehen alle Teile still, zurueck auf ABSENT und neuen Ladevorgang vorbereiten
            if (!isMoving) this.soyuzStatus = SoyuzStatus.ABSENT;
            this.loadedType = -1;
        } else {
            this.loadedType = ItemSoyuz.skinOf(inventory.getStackInSlot(SLOT_ROCKET));
        }

        if (this.energy >= CONSUMPTION) {
            this.updateStates(world);
            this.move();
            this.energy -= CONSUMPTION;
        }

        for (int i = 0; i <= INDEX_STRUT5; i++) {
            if (finishedMoving(i) && wasMoving(i)) {
                Direction dir = facing();
                Direction rot = dir.getClockWise();
                double x = worldPosition.getX() + 0.5 - dir.getStepX() * 4 + rot.getStepX() * 2;
                double z = worldPosition.getZ() + 0.5 - dir.getStepZ() * 4 + rot.getStepZ() * 2;
                world.playSound(null, x, worldPosition.getY() + 25, z, com.hbm_m.sound.HbmSoundsNT.get("hbm:door.sliding_seal_stop"), SoundSource.BLOCKS, 35F, 0.75F);
            }
        }

        setChanged();
        sendUpdateToClient();
    }

    private void clientTick() {

        for (int i = 0; i < this.positions.length; i++) {
            this.prevPositions[i] = this.positions[i];
            if (this.turnProgress > 0) {
                this.positions[i] = this.positions[i] + ((this.syncPositions[i] - this.positions[i]) / (float) this.turnProgress);
            } else {
                this.positions[i] = this.syncPositions[i];
            }
        }
        if (this.turnProgress > 0) --this.turnProgress;

        try {
            Class.forName("com.hbm_m.client.sound.LaunchpadSoyuzClient").getMethod("tick", LaunchpadSoyuzBlockEntity.class).invoke(null, this);
        } catch (ReflectiveOperationException ignored) { }
    }

    public void updateStates(ServerLevel world) {

        if (this.soyuzStatus == SoyuzStatus.ABSENT) {

            /// Ruecklauf ///

            // Streben einfahren
            if (this.strutStatus == ComponentStatus.DEPLOY) {
                this.strutStatus = ComponentStatus.RETRACT;
                for (int i = 0; i <= INDEX_STRUT5; i++) {
                    setTarget(i, false, 60 + world.random.nextInt(21)); // 3-4 Sekunden
                }
            }

            // zuerst den Wagen wegschicken
            if (this.carriageStatus == ComponentStatus.DEPLOY) {
                this.carriageStatus = ComponentStatus.RETRACT;
                setTarget(INDEX_CARRIAGE, false, 100); // 5 Sekunden
            }

            // steht der Wagen, kippen, dann den Rotor einfahren
            if (this.carriageStatus == ComponentStatus.RETRACT && finishedMoving(INDEX_CARRIAGE)) {
                // Wagen hat den Prellbock erreicht: kippen
                if (wasMoving(INDEX_CARRIAGE)) setTarget(INDEX_TILT, true, 3);

                // nach dem Zurueckkippen
                if (this.target[INDEX_TILT] == 0 && this.rotorStatus == ComponentStatus.DEPLOY) {
                    this.rotorStatus = ComponentStatus.RETRACT;
                    setTarget(INDEX_ROTOR, false, 100); // 5 Sekunden
                }
            }

            // Kippen zuruecknehmen
            if (this.target[INDEX_TILT] > 0 && finishedMoving(INDEX_TILT)) {
                setTarget(INDEX_TILT, false, 3);
            }

            /// Beladen ///

            // starten, wenn eine Rakete da ist und Wagen und Rotor ganz eingefahren sind
            if (hasRocketLoaded()
                    && this.carriageStatus == ComponentStatus.RETRACT && finishedMoving(INDEX_CARRIAGE)
                    && this.rotorStatus == ComponentStatus.RETRACT && finishedMoving(INDEX_ROTOR)) {

                this.carriageStatus = ComponentStatus.DEPLOY;
                setTarget(INDEX_CARRIAGE, true, 200); // 10 Sekunden

                this.soyuzStatus = SoyuzStatus.LOADING;
                return; // bei Statuswechsel immer abbrechen
            }
        }

        if (this.soyuzStatus == SoyuzStatus.LOADING) {

            // ist der Wagen angekommen, Rotor starten und die Rakete auf die Rampe heben
            if (this.rotorStatus == ComponentStatus.RETRACT && finishedMoving(INDEX_CARRIAGE)) {
                this.rotorStatus = ComponentStatus.DEPLOY;
                setTarget(INDEX_ROTOR, true, 200); // 10 Sekunden
            }

            if (this.carriageStatus == ComponentStatus.DEPLOY && finishedMoving(INDEX_CARRIAGE)
                    && this.rotorStatus == ComponentStatus.DEPLOY && finishedMoving(INDEX_ROTOR)) {

                // Wagen und Rotor in Stellung: Streben ausfahren
                if (this.strutStatus == ComponentStatus.RETRACT) {
                    this.strutStatus = ComponentStatus.DEPLOY;
                    for (int i = 0; i <= INDEX_STRUT5; i++) {
                        setTarget(i, true, 60 + world.random.nextInt(21)); // 3-4 Sekunden
                    }
                } else {
                    // Streben angelegt: Rakete steht, betanken
                    boolean strutsDeployed = true;
                    for (int i = 0; i <= INDEX_STRUT5; i++) {
                        if (!finishedMoving(i)) strutsDeployed = false;
                    }
                    if (strutsDeployed) {
                        this.fuelCountdown = FUEL_DURATION;
                        this.soyuzStatus = SoyuzStatus.FUELING;
                        return;
                    }
                }
            }
        }

        if (this.soyuzStatus == SoyuzStatus.FUELING) {
            if (hasAllFuel()) {
                if (this.fuelCountdown > 0) {
                    this.fuelCountdown--;
                } else {
                    this.soyuzStatus = SoyuzStatus.READY;
                    return;
                }
            }
        }

        if (this.soyuzStatus == SoyuzStatus.READY) {
            // fehlt der Treibstoff wieder, zurueck zum Betanken
            if (!hasAllFuel()) {
                this.fuelCountdown = FUEL_DURATION;
                this.soyuzStatus = SoyuzStatus.FUELING;
                return;
            }
        }

        if (this.soyuzStatus == SoyuzStatus.LAUNCHING) {

            // Wagen zurueck
            if (this.carriageStatus == ComponentStatus.DEPLOY) {
                this.carriageStatus = ComponentStatus.RETRACT;
                setTarget(INDEX_CARRIAGE, false, 100); // 5 Sekunden
            }

            // Rotor zurueck
            if (this.carriageStatus == ComponentStatus.RETRACT && finishedMoving(INDEX_CARRIAGE)) {
                if (wasMoving(INDEX_CARRIAGE)) setTarget(INDEX_TILT, true, 3);

                if (this.target[INDEX_TILT] == 0 && this.rotorStatus == ComponentStatus.DEPLOY) {
                    this.rotorStatus = ComponentStatus.RETRACT;
                    setTarget(INDEX_ROTOR, false, 100); // 5 Sekunden
                }
            }

            if (this.target[INDEX_TILT] > 0 && finishedMoving(INDEX_TILT)) {
                setTarget(INDEX_TILT, false, 3);
            }

            if (this.countdown > 0) {
                this.countdown--;

                if (this.countdown % 100 == 0 && this.countdown > 0)
                    world.playSound(null, worldPosition, com.hbm_m.sound.HbmSoundsNT.get("hbm:alarm.hatch"), SoundSource.BLOCKS, 100F, 1.1F);
                if (this.countdown == 20)
                    world.playSound(null, worldPosition, com.hbm_m.sound.HbmSoundsNT.get("hbm:entity.soyuzTakeoff"), SoundSource.BLOCKS, 100F, 1.1F);

            } else {

                if (canLaunch()) {
                    this.soyuzStatus = SoyuzStatus.ABSENT;
                    this.liftOff(world);
                } else {
                    this.soyuzStatus = SoyuzStatus.READY;
                }

                for (int i = 0; i <= INDEX_STRUT5; i++) {
                    setTarget(i, false, 18 + world.random.nextInt(8)); // rund 1 Sekunde
                }
            }
        }
    }

    public boolean hasRocketLoaded() { return inventory.getStackInSlot(SLOT_ROCKET).getItem() instanceof ItemSoyuz; }
    public boolean finishedMoving(int index) { return this.positions[index] == this.target[index]; }
    public boolean wasMoving(int index) { return this.positions[index] != this.prevPositions[index]; }

    public boolean hasAllFuel() { return hasJetFuel() && hasOxidizer(); }
    public boolean hasJetFuel() { return this.tanks[0].getFill() >= FUEL_PER_LAUNCH; }
    public boolean hasOxidizer() { return this.tanks[1].getFill() >= FUEL_PER_LAUNCH; }

    public void setTarget(int index, boolean deploy, int duration) {
        this.target[index] = deploy ? 1F : 0F;
        this.speed[index] = 1F / duration;
    }

    public void move() {
        for (int i = 0; i < this.positions.length; i++) {
            this.prevPositions[i] = this.positions[i];
            if (Math.abs(this.positions[i] - this.target[i]) <= this.speed[i]) {
                this.positions[i] = this.target[i];
            } else if (this.positions[i] < this.target[i]) {
                this.positions[i] += this.speed[i];
            } else {
                this.positions[i] -= this.speed[i];
            }
        }
    }

    public float getInterpPos(int index, float interp) {
        return prevPositions[index] + (positions[index] - prevPositions[index]) * interp;
    }

    public boolean canLaunch() {

        // Voraussetzungen fuer beide Modi
        if (this.loadedType < 0) return false;
        if (!hasAllFuel()) return false;
        if (this.energy < CONSUMPTION) return false;

        // Fracht: Zielgeraet und mindestens ein belegter Frachtslot
        if (this.cargoMode) {
            if (inventory.getStackInSlot(SLOT_DESIGNATOR).isEmpty()) return false;
            for (int i = SLOT_CARGO_START; i < SLOT_COUNT; i++) {
                if (!inventory.getStackInSlot(i).isEmpty()) return true;
            }
            return false;
        }

        // Satellit, wo noetig mit Landemodul
        if (orbital() == 1) return false;
        return !inventory.getStackInSlot(SLOT_SATELLITE).isEmpty();
    }

    public void liftOff(ServerLevel world) {

        SoyuzEntity soyuz = ModEntities.SOYUZ.get().create(world);
        if (soyuz == null) return;
        Vec3 c = padCenter();
        soyuz.initLaunch(c.x, worldPosition.getY() + 4, c.z, this.cargoMode ? 1 : 0);
        soyuz.setSkin(this.loadedType);

        tanks[0].setFill(tanks[0].getFill() - FUEL_PER_LAUNCH);
        tanks[1].setFill(tanks[1].getFill() - FUEL_PER_LAUNCH);

        if (!this.cargoMode) {
            List<ItemStack> sat = new ArrayList<>();
            sat.add(inventory.getStackInSlot(SLOT_SATELLITE));
            soyuz.setPayload(sat);
            if (orbital() == 2) inventory.setStackInSlot(SLOT_LANDER, ItemStack.EMPTY);
            inventory.setStackInSlot(SLOT_SATELLITE, ItemStack.EMPTY);

        } else {

            List<ItemStack> payload = new ArrayList<>();
            for (int i = SLOT_CARGO_START; i < SLOT_COUNT; i++) {
                payload.add(inventory.getStackInSlot(i));
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
            soyuz.setPayload(payload);

            // Original liest xCoord/zCoord aus dem NBT des Zielgeraets; im Port liefert IDesignatorItem die Koordinaten
            ItemStack designatorStack = inventory.getStackInSlot(SLOT_DESIGNATOR);
            int targetX = worldPosition.getX();
            int targetZ = worldPosition.getZ();
            if (designatorStack.getItem() instanceof IDesignatorItem designator
                    && designator.isReady(world, designatorStack, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ())) {
                Vec3 coords = designator.getCoords(world, designatorStack, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
                targetX = (int) Math.floor(coords.x);
                targetZ = (int) Math.floor(coords.z);
            }
            soyuz.setTarget(targetX, targetZ);
        }

        world.addFreshEntity(soyuz);
        inventory.setStackInSlot(SLOT_ROCKET, ItemStack.EMPTY);
        setChanged();
    }

    /** 0 = kein Landemodul noetig, 1 = noetig und fehlt, 2 = noetig und eingelegt. */
    public int orbital() {
        if (this.cargoMode) return 0;
        if (needsOrbiter(inventory.getStackInSlot(SLOT_SATELLITE))) {
            return inventory.getStackInSlot(SLOT_LANDER).is(ModItems.MISSILE_SOYUZ_LANDER.get()) ? 2 : 1;
        }
        return 0;
    }

    /** Original: Gerald und der Mondbergbau brauchen das Landemodul. */
    public static boolean needsOrbiter(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ModItems.SAT_GERALD.get()) || stack.is(ModItems.SAT_LUNAR_MINER.get()));
    }

    // ==================== Steuerung ====================

    /** Original {@code getUseRange}: 50 Bloecke. */
    @Override
    public boolean hasPermission(Player player) {
        return player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= 50 * 50;
    }

    @Override
    public void receiveControl(CompoundTag data) {
        if (data.contains("cargo")) {
            this.cargoMode = data.getBoolean("cargo");
            setChanged();
        }
        if (data.contains("launch")) {
            if (this.soyuzStatus == SoyuzStatus.READY && canLaunch()) {
                this.soyuzStatus = SoyuzStatus.LAUNCHING;
                this.countdown = COUNTDOWN_DURATION;
                setChanged();
            }
        }
    }

    // ==================== Slots / Fluide ====================

    @Override
    protected boolean isItemValidForSlot(int slot, @NotNull ItemStack stack) {
        if (slot == SLOT_ROCKET) return stack.getItem() instanceof ItemSoyuz;
        if (slot == SLOT_DESIGNATOR) return stack.getItem() instanceof IDesignatorItem;
        if (slot == SLOT_SATELLITE) return stack.getItem() instanceof ISatChip && !cargoMode;
        if (slot == SLOT_LANDER) return stack.is(ModItems.MISSILE_SOYUZ_LANDER.get()) && !cargoMode;
        if (slot == SLOT_FUEL_OUT || slot == SLOT_OXIDIZER_OUT) return false;
        if (slot == SLOT_BATTERY) return isEnergyProviderItem(stack);
        if (slot >= SLOT_CARGO_START) {
            if (!cargoMode) return false;
            // nur, was nicht in die Slots 0-3 gehoert
            for (int i = SLOT_ROCKET; i <= SLOT_LANDER; i++) if (isItemValidForSlot(i, stack)) return false;
            return true;
        }
        return true;
    }

    @Override public FluidTank[] getAllTanks() { return tanks; }
    @Override public FluidTank[] getReceivingTanks() { return tanks; }

    @Override
    public boolean canConnect(Fluid fluid, Direction fromDir) {
        return fromDir != null;
    }

    @Override
    public boolean isLoaded() {
        return level != null && !isRemoved() && level.isLoaded(worldPosition);
    }

    // ==================== NBT ====================

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putLong("power", energy);
        tanks[0].writeToNBT(tag, "tank0");
        tanks[1].writeToNBT(tag, "tank1");
        for (int i = 0; i < 8; i++) {
            tag.putFloat("p" + i, positions[i]);
            tag.putFloat("s" + i, speed[i]);
            tag.putFloat("t" + i, target[i]);
        }
        tag.putInt("soyuzStatus", soyuzStatus.ordinal());
        tag.putInt("strutStatus", strutStatus.ordinal());
        tag.putInt("carriageStatus", carriageStatus.ordinal());
        tag.putInt("rotorStatus", rotorStatus.ordinal());
        tag.putBoolean("cargoMode", cargoMode);
        tag.putInt("fuelCountdown", fuelCountdown);
        tag.putInt("countdown", countdown);
        tag.putInt("loadedType", loadedType);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        if (!tag.contains("power")) return;
        energy = tag.getLong("power");
        tanks[0].readFromNBT(tag, "tank0");
        tanks[1].readFromNBT(tag, "tank1");
        for (int i = 0; i < 8; i++) {
            positions[i] = tag.getFloat("p" + i);
            speed[i] = tag.getFloat("s" + i);
            target[i] = tag.getFloat("t" + i);
        }
        soyuzStatus = byOrdinal(SoyuzStatus.values(), tag.getInt("soyuzStatus"));
        strutStatus = byOrdinal(ComponentStatus.values(), tag.getInt("strutStatus"));
        carriageStatus = byOrdinal(ComponentStatus.values(), tag.getInt("carriageStatus"));
        rotorStatus = byOrdinal(ComponentStatus.values(), tag.getInt("rotorStatus"));
        cargoMode = tag.getBoolean("cargoMode");
        fuelCountdown = tag.getInt("fuelCountdown");
        countdown = tag.getInt("countdown");
        loadedType = tag.contains("loadedType") ? tag.getInt("loadedType") : -1;
    }

    private static <E> E byOrdinal(E[] values, int ordinal) {
        return values[Math.max(0, Math.min(values.length - 1, ordinal))];
    }

    /** Original {@code deserialize}: neue Positionen werden ueber drei Ticks angefahren statt gesprungen. */
    @Override
    protected void applyClientUpdate(@NotNull CompoundTag tag) {
        float[] current = positions.clone();
        super.applyClientUpdate(tag);
        for (int i = 0; i < positions.length; i++) {
            float newSync = positions[i];
            positions[i] = current[i];
            if (syncPositions[i] != newSync) {
                syncPositions[i] = newSync;
                turnProgress = 3;
            }
        }
    }

    // ==================== Sonstiges ====================

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.hbm_m.launchpad_soyuz");
    }

    @Override
    public @NotNull Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new LaunchpadSoyuzMenu(containerId, playerInventory, this);
    }

    /** Original: unendlich; hier die ganze Anlage samt 58 Bloecke langer Schienen und Turm. */
    //? if forge {
    @Override
    //?}
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.getX() - 60, worldPosition.getY() - 2, worldPosition.getZ() - 60,
                worldPosition.getX() + 61, worldPosition.getY() + 70, worldPosition.getZ() + 61);
    }

    public enum SoyuzStatus {
        ABSENT,    // keine Rakete: alle Teile zurueck in Grundstellung
        LOADING,   // Rakete wird zur Rampe gebracht
        FUELING,   // Rakete steht, Betankung laeuft
        READY,     // startbereit
        LAUNCHING  // Countdown laeuft
    }

    public enum ComponentStatus {
        DEPLOY, RETRACT
    }

    //? if forge {
    /** Original {@code getAccessibleSlotsFromSide}: Rakete, Satellit, Landemodul und Fracht. */
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(Direction side) { return ACCESSIBLE; }
                @Override public boolean canInsert(int slot, ItemStack stack, Direction side) { return isItemValidForSlot(slot, stack); }
                @Override public boolean canExtract(int slot, ItemStack stack, Direction side) { return false; }
            });

    @Override
    public @NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(@NotNull net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && side != null) return sidedItems.get(side).cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        sidedItems.invalidate();
    }
    //?} elif neoforge {
    /*/^* Original {@code getAccessibleSlotsFromSide}: Rakete, Satellit, Landemodul und Fracht. ^/
    private final com.hbm_m.blockentity.SidedItemAccess sidedItems = new com.hbm_m.blockentity.SidedItemAccess(() -> inventory,
            new com.hbm_m.blockentity.SidedItemAccess.Rules() {
                @Override public int[] accessibleSlots(Direction side) { return ACCESSIBLE; }
                @Override public boolean canInsert(int slot, ItemStack stack, Direction side) { return isItemValidForSlot(slot, stack); }
                @Override public boolean canExtract(int slot, ItemStack stack, Direction side) { return false; }
            });

    @Override
    public <T> com.hbm_m.platform.LazyCap<T> getHbmCapability(com.hbm_m.platform.HbmCap<T> cap, @org.jetbrains.annotations.Nullable net.minecraft.core.Direction side) {
        if (cap == com.hbm_m.platform.HbmCap.ITEM_HANDLER && side != null) return sidedItems.get(side).cast();
        return super.getHbmCapability(cap, side);
    }

    @Override
    public void invalidateHbmCaps() {
        super.invalidateHbmCaps();
        sidedItems.invalidate();
    }
    *///?}

    private static final int[] ACCESSIBLE = {
            SLOT_ROCKET, SLOT_SATELLITE, SLOT_LANDER,
            9, 10, 11, 12, 13, 14, 15, 16, 17,
            18, 19, 20, 21, 22, 23, 24, 25, 26
    };
}

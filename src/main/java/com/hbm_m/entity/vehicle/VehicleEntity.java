package com.hbm_m.entity.vehicle;

import java.util.List;
import java.util.UUID;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.explosion.vanillant.ExplosionVNT;
import com.hbm_m.extprop.HbmPlayerProps;
import com.hbm_m.handler.EnumKeybind;
import com.hbm_m.interfaces.IOwnedMachine;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.menu.VehicleMenu;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.platform.ModItemStackHandler;
import com.hbm_m.sound.HbmSoundsNT;

import dev.architectury.registry.menu.MenuRegistry;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * Gemeinsame Grundlage der Fahrzeuge: Lebenspunkte, Treibstofftank, Laderaum fuer Munition, GUI und Bedienung.
 *
 * <p><b>Bedienung.</b> Rechtsklick steigt ein. Schleichen und Rechtsklick, oder die Inventartaste vom Fahrersitz aus,
 * oeffnet das GUI. Ein Rechtsklick mit vollem Kanister tankt, einer mit einer Stahlplatte repariert.
 *
 * <p><b>Waffen.</b> Jede {@link Weapon} zieht ihre Munition aus eigenen Plaetzen im Laderaum. Der Bestand wird als
 * Zahl uebertragen, weil der Client den Laderaum nur bei offenem GUI kennt.
 *
 * <p>Winkel folgen der Minecraft-Konvention: vorn ist {@code (-sin yaw, 0, cos yaw)}, positiver Pitch neigt die Nase
 * nach unten. Im Fahrzeugraum ist +Z vorn und +X links.
 */
public abstract class VehicleEntity extends Entity implements MenuProvider, HasCustomInventoryScreen, IOwnedMachine {

    public static final int SLOT_FUEL_IN = 0;
    public static final int SLOT_FUEL_OUT = 1;
    public static final int FIRST_AMMO_SLOT = 2;

    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AMMO_A = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AMMO_B = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);

    private static final double[] NO_PARTS = {};
    private static final int AMMO_COUNT_INTERVAL = 10;
    private static final float REPAIR_PER_PLATE = 25.0F;

    /**
     * Eine Waffe und ihre Munitionsplaetze.
     *
     * @param label         Kurzname fuer Anzeige und GUI
     * @param ammo          zulaessige Munition
     * @param roundsPerItem Schuss je Gegenstand, ein Gurt hat viele
     * @param slots         Zahl der Plaetze
     */
    public record Weapon(String label, List<Item> ammo, int roundsPerItem, int slots) {
    }

    private static final class Hold extends ModItemStackHandler {
        Hold(int size) {
            super(size);
        }
    }

    private final List<Weapon> weapons;
    private final ModItemStackHandler inventory;
    private final FluidTank tank;
    private final VehiclePart[] parts;
    private final int[] chambered = new int[2];
    private final Item[] chamberedType = new Item[2];

    private double fuelDebt;
    @Nullable
    private UUID ownerUuid;

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private float lerpYaw;
    private float lerpPitch;

    protected VehicleEntity(EntityType<? extends VehicleEntity> type, Level level) {
        super(type, level);
        this.weapons = createWeapons();
        this.inventory = new Hold(slotCount());
        this.tank = new FluidTank(fuelType(), fuelCapacity());
        this.parts = new VehiclePart[partOffsets().length];
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i] = new VehiclePart(this, partWidth(), partHeight());
        }
    }

    // -- Steckbrief ----------------------------------------------------------------

    public abstract float maxHealth();

    public abstract Fluid fuelType();

    /** Tankinhalt in mB. */
    public abstract int fuelCapacity();

    /** Hoechstens zwei Waffen, in der Reihenfolge der Munitionsplaetze. Wird einmal beim Erzeugen gefragt. */
    protected List<Weapon> createWeapons() {
        return List.of();
    }

    public final List<Weapon> weapons() {
        return this.weapons;
    }

    /** Lage der zusaetzlichen Trefferkoerper entlang der Laengsachse, leer = nur der eigene. */
    protected double[] partOffsets() {
        return NO_PARTS;
    }

    protected float partWidth() {
        return getType().getWidth();
    }

    protected float partHeight() {
        return getType().getHeight();
    }

    /** Sitz des Fahrers im Fahrzeugraum. */
    protected abstract Vec3 seat();

    /** Uebersetzungsschluessel der Bedienhinweise beim Einsteigen. */
    protected abstract String controlsKey();

    /** Schaltflaechen im GUI, als Uebersetzungsschluessel. Der Platz in der Liste ist die Nummer in {@link #action}. */
    public List<String> actions() {
        return List.of();
    }

    public void action(int id, ServerPlayer player) {
    }

    /** Abstand der Aussenkamera in Bloecken. */
    public float cameraDistance() {
        return 10.0F;
    }

    public String engineSound() {
        return "hbm:block.engine";
    }

    public boolean isEngineRunning() {
        return isVehicle() && hasFuel();
    }

    /** Last zwischen 0 und 1, steuert Tonhoehe und Lautstaerke. */
    public abstract float engineLoad();

    /** Erste Zeile der Fahreranzeige. */
    public abstract String speedLine();

    /** Zusatzzeile der Fahreranzeige, leer = keine. */
    public String statusLine() {
        return "";
    }

    // -- Daten -----------------------------------------------------------------------

    //? if < 1.21.1 {
    @Override
    protected void defineSynchedData() {
        this.entityData.define(HEALTH, maxHealth());
        this.entityData.define(FUEL, 0);
        this.entityData.define(AMMO_A, 0);
        this.entityData.define(AMMO_B, 0);
    }
    //?} else {
    /*@Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(HEALTH, maxHealth());
        builder.define(FUEL, 0);
        builder.define(AMMO_A, 0);
        builder.define(AMMO_B, 0);
    }
    *///?}

    public float getHealth() { return this.entityData.get(HEALTH); }
    public float getHealthFraction() { return Mth.clamp(getHealth() / maxHealth(), 0.0F, 1.0F); }
    public int getFuel() { return this.entityData.get(FUEL); }
    public float getFuelFraction() { return getFuel() / (float) fuelCapacity(); }
    public int getAmmo(int weapon) { return this.entityData.get(weapon == 0 ? AMMO_A : AMMO_B); }
    public ModItemStackHandler getInventory() { return this.inventory; }

    protected void setHealth(float value) { this.entityData.set(HEALTH, Mth.clamp(value, 0.0F, maxHealth())); }

    @Override
    public void setOwner(UUID owner) { this.ownerUuid = owner; }

    @Nullable
    @Override
    public UUID getOwner() { return this.ownerUuid; }

    public int slotCount() {
        int count = FIRST_AMMO_SLOT;
        for (Weapon weapon : weapons()) {
            count += weapon.slots();
        }
        return count;
    }

    public int firstSlot(int weapon) {
        int slot = FIRST_AMMO_SLOT;
        for (int i = 0; i < weapon; i++) {
            slot += weapons().get(i).slots();
        }
        return slot;
    }

    /** Was in den Platz darf. Der Ausgang nimmt nichts an, der Eingang jeden Behaelter. */
    public boolean accepts(int slot, ItemStack stack) {
        if (slot == SLOT_FUEL_IN) {
            return true;
        }
        for (int i = 0; i < weapons().size(); i++) {
            int first = firstSlot(i);
            if (slot >= first && slot < first + weapons().get(i).slots()) {
                return weapons().get(i).ammo().contains(stack.getItem());
            }
        }
        return false;
    }

    // -- Teile -----------------------------------------------------------------------

    /** Die Teile tragen die Nummern direkt hinter dem Fahrzeug, auf Server und Client gleich. */
    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts == null) {
            return;
        }
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i].setId(id + i + 1);
        }
    }

    @Override
    public boolean isMultipartEntity() { return this.parts.length > 0; }

    @Override
    public VehiclePart[] getParts() { return this.parts; }

    protected void placeParts() {
        double[] offsets = partOffsets();
        for (int i = 0; i < this.parts.length; i++) {
            Vec3 at = onBody(0.0D, 0.0D, offsets[i]);
            this.parts[i].setPos(at.x, at.y, at.z);
        }
    }

    @Override
    public boolean canCollideWith(@NotNull Entity other) {
        return !(other instanceof VehiclePart part && part.getParent() == this) && super.canCollideWith(other);
    }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean canBeCollidedWith() { return !isRemoved(); }
    @Override public boolean isPushable() { return false; }

    /** Punkt am Rumpf in Weltkoordinaten, Laengsneigung eingerechnet: nach links, nach oben, nach vorn. */
    public Vec3 onBody(double left, double up, double forward) {
        double heading = Math.toRadians(getYRot());
        double sin = Math.sin(heading);
        double cos = Math.cos(heading);
        return new Vec3(getX() + left * cos - forward * sin,
                getY() + up - Math.tan(Math.toRadians(getXRot())) * forward,
                getZ() + forward * cos + left * sin);
    }

    // -- Takt ------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            if (fillFromHold()) {
                this.entityData.set(FUEL, this.tank.getFill());
            }
            if (this.tickCount % AMMO_COUNT_INTERVAL == 1) {
                countAmmo();
            }
            serverTick(server);
        } else {
            glide();
            clientTick();
            com.hbm_m.client.VehicleClient.onEntityTick(this);
        }
        placeParts();
    }

    protected abstract void serverTick(ServerLevel server);

    protected void clientTick() {
    }

    private void glide() {
        if (this.lerpSteps > 0) {
            double x = getX() + (this.lerpX - getX()) / this.lerpSteps;
            double y = getY() + (this.lerpY - getY()) / this.lerpSteps;
            double z = getZ() + (this.lerpZ - getZ()) / this.lerpSteps;
            setYRot(getYRot() + Mth.wrapDegrees(this.lerpYaw - getYRot()) / this.lerpSteps);
            setXRot(getXRot() + (this.lerpPitch - getXRot()) / this.lerpSteps);
            this.lerpSteps--;
            setPos(x, y, z);
        }
    }

    @Override
    //? if < 1.21.1 {
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
    //?} else {
    /*public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
    *///?}
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpYaw = yRot;
        this.lerpPitch = xRot;
        this.lerpSteps = steps + 2;
    }

    // -- Treibstoff --------------------------------------------------------------------

    private boolean fillFromHold() {
        ItemStack[] slots = {this.inventory.getStackInSlot(SLOT_FUEL_IN), this.inventory.getStackInSlot(SLOT_FUEL_OUT)};
        if (slots[SLOT_FUEL_IN].isEmpty() || !this.tank.loadTank(SLOT_FUEL_IN, SLOT_FUEL_OUT, slots)) {
            return false;
        }
        this.inventory.setStackInSlot(SLOT_FUEL_IN, slots[SLOT_FUEL_IN]);
        this.inventory.setStackInSlot(SLOT_FUEL_OUT, slots[SLOT_FUEL_OUT]);
        return true;
    }

    public boolean hasFuel() {
        return getFuel() > 0;
    }

    /** Verbraucht Treibstoff. Bruchteile eines mB sammeln sich, bis es fuer ein ganzes reicht. */
    protected void burn(double amount) {
        this.fuelDebt += amount;
        int whole = (int) this.fuelDebt;
        if (whole > 0) {
            this.fuelDebt -= whole;
            setFuel(getFuel() - whole);
        }
    }

    public void setFuel(int amount) {
        this.tank.setFluid(fuelType(), Mth.clamp(amount, 0, fuelCapacity()));
        this.entityData.set(FUEL, this.tank.getFill());
    }

    // -- Munition ----------------------------------------------------------------------

    private void countAmmo() {
        for (int i = 0; i < Math.min(2, weapons().size()); i++) {
            Weapon weapon = weapons().get(i);
            int rounds = this.chambered[i];
            int first = firstSlot(i);
            for (int slot = first; slot < first + weapon.slots(); slot++) {
                rounds += this.inventory.getStackInSlot(slot).getCount() * weapon.roundsPerItem();
            }
            this.entityData.set(i == 0 ? AMMO_A : AMMO_B, rounds);
        }
    }

    /** Nimmt einen Schuss und liefert, welche Munition es war. {@code null}, wenn nichts mehr da ist. */
    @Nullable
    protected Item takeRound(int index) {
        Weapon weapon = weapons().get(index);
        int first = firstSlot(index);
        for (int slot = first; this.chambered[index] <= 0 && slot < first + weapon.slots(); slot++) {
            ItemStack stack = this.inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                this.chamberedType[index] = stack.getItem();
                this.chambered[index] = weapon.roundsPerItem();
                ItemStack rest = stack.copy();
                rest.shrink(1);
                this.inventory.setStackInSlot(slot, rest);
            }
        }
        boolean loaded = this.chambered[index] > 0;
        if (loaded) {
            this.chambered[index]--;
        }
        countAmmo();
        return loaded ? this.chamberedType[index] : null;
    }

    // -- Insassen ------------------------------------------------------------------------

    @Nullable
    protected Player getDriver() {
        return getFirstPassenger() instanceof Player player ? player : null;
    }

    protected static double axis(HbmPlayerProps keys, EnumKeybind positive, EnumKeybind negative) {
        return (keys.getKeyPressed(positive) ? 1.0D : 0.0D) - (keys.getKeyPressed(negative) ? 1.0D : 0.0D);
    }

    @Override
    protected boolean canAddPassenger(@NotNull Entity passenger) { return getPassengers().isEmpty(); }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() { return null; }

    @Override
    protected void positionRider(@NotNull Entity passenger, @NotNull MoveFunction move) {
        Vec3 seat = seat();
        Vec3 at = onBody(seat.x, seat.y, seat.z);
        move.accept(passenger, at.x, at.y, at.z);
    }

    /** Falsch, solange niemand einsteigen darf, etwa im Absturz. */
    protected boolean mayBoard() { return true; }

    protected void onBoarded(Player player) {
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide && player.getVehicle() != this) {
            if (player.isSecondaryUseActive()) {
                openCustomInventoryScreen(player);
            } else if (!refuelByHand(player) && !repairByHand(player)
                    && mayBoard() && getPassengers().isEmpty() && player.startRiding(this)) {
                onBoarded(player);
                player.displayClientMessage(Component.translatable(
                        hasFuel() ? controlsKey() : "message.hbm_m.vehicle.no_fuel"), true);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private boolean refuelByHand(Player player) {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            return false;
        }
        ItemStack single = held.copy();
        single.setCount(1);
        ItemStack[] slots = {single, ItemStack.EMPTY};
        if (!this.tank.loadTank(0, 1, slots)) {
            return false;
        }
        this.entityData.set(FUEL, this.tank.getFill());
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
            for (ItemStack left : slots) {
                if (left != null && !left.isEmpty() && !player.getInventory().add(left)) {
                    player.drop(left, false);
                }
            }
        }
        player.displayClientMessage(Component.translatable("message.hbm_m.vehicle.fuel", getFuel(), fuelCapacity()), true);
        return true;
    }

    private boolean repairByHand(Player player) {
        ItemStack held = player.getMainHandItem();
        if (getHealth() >= maxHealth() || held.isEmpty() || held.getItem() != repairItem()) {
            return false;
        }
        setHealth(getHealth() + REPAIR_PER_PLATE);
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.6F, 1.3F);
        player.displayClientMessage(Component.translatable("message.hbm_m.vehicle.repaired",
                Math.round(getHealthFraction() * 100.0F)), true);
        return true;
    }

    @Nullable
    private static Item repairItem() {
        return ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE);
    }

    // -- GUI -------------------------------------------------------------------------------

    @Override
    public void openCustomInventoryScreen(@NotNull Player player) {
        if (player instanceof ServerPlayer server) {
            MenuRegistry.openExtendedMenu(server, this, buf -> buf.writeVarInt(getId()));
        }
    }

    @Override
    public AbstractContainerMenu createMenu(int id, @NotNull Inventory inventory, @NotNull Player player) {
        return new VehicleMenu(id, inventory, this);
    }

    public boolean isReachable(Player player) {
        double reach = 8.0D + getParts().length * 2.0D;
        return !isRemoved() && (player.getVehicle() == this || player.distanceToSqr(this) < reach * reach);
    }

    // -- Schaden ---------------------------------------------------------------------------

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        if (isInvulnerableTo(source) || level().isClientSide || isRemoved()) {
            return false;
        }
        if (source.getDirectEntity() instanceof Player player && player.getAbilities().instabuild) {
            ejectPassengers();
            dropContents();
            discard();
            return true;
        }
        setHealth(getHealth() - amount * damageFactor(source, amount));
        if (getHealth() <= 0.0F && level() instanceof ServerLevel server) {
            onDestroyed(server);
        }
        return true;
    }

    /** Panzerung: 1 = voller Schaden. */
    protected float damageFactor(DamageSource source, float amount) { return 1.0F; }

    protected void onDestroyed(ServerLevel server) {
        blowUp(server, 12.0F);
    }

    protected void blowUp(ServerLevel server, float strength) {
        ejectPassengers();
        discard();
        new ExplosionVNT(server, getX(), getY() + 1.5D, getZ(), strength).makeStandard().explode();
        // Nach der Explosion, sonst vernichtet sie den Inhalt gleich mit.
        dropContents();
    }

    protected void dropContents() {
        for (int slot = 0; slot < this.inventory.getSlots(); slot++) {
            Containers.dropItemStack(level(), getX(), getY() + 1.0D, getZ(), this.inventory.getStackInSlot(slot));
            this.inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    protected void playSound(ServerLevel server, Vec3 at, String sound, float volume, float pitch) {
        server.playSound(null, at.x, at.y, at.z, HbmSoundsNT.get(sound), SoundSource.NEUTRAL, volume, pitch);
    }

    // -- Speichern -------------------------------------------------------------------------

    /** Zustand, der auch ausserhalb der Entity weitergereicht wird, etwa wenn aus dem Topol-M ein Block wird. */
    public CompoundTag saveVehicle() {
        CompoundTag tag = new CompoundTag();
        tag.put("hold", this.inventory.serialize(level().registryAccess()));
        tag.putFloat("health", getHealth());
        tag.putInt("fuel", getFuel());
        tag.putInt("chamberedA", this.chambered[0]);
        tag.putInt("chamberedB", this.chambered[1]);
        if (this.ownerUuid != null) {
            tag.putUUID("owner", this.ownerUuid);
        }
        return tag;
    }

    public void loadVehicle(CompoundTag tag) {
        if (!tag.contains("health")) {
            return;
        }
        CompoundTag hold = tag.getCompound("hold");
        hold.putInt("Size", this.inventory.getSlots());
        this.inventory.deserialize(hold, level().registryAccess());
        setHealth(tag.getFloat("health"));
        setFuel(tag.getInt("fuel"));
        this.chambered[0] = tag.getInt("chamberedA");
        this.chambered[1] = tag.getInt("chamberedB");
        for (int i = 0; i < Math.min(2, weapons().size()); i++) {
            this.chamberedType[i] = weapons().get(i).ammo().get(0);
        }
        this.ownerUuid = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag) { loadVehicle(tag.getCompound("vehicle")); }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag) { tag.put("vehicle", saveVehicle()); }
}

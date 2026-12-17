package com.hbm_m.inventory.menu;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.vehicle.VehicleEntity;
import com.hbm_m.platform.ModItemStackHandler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Tank, Munition und Schaltflaechen eines Fahrzeugs. Die Plaetze richten sich nach seinen Waffen. */
public class VehicleMenu extends AbstractContainerMenu {

    public static final int FUEL_X = 30;
    public static final int FUEL_IN_Y = 18;
    public static final int FUEL_OUT_Y = 54;
    public static final int AMMO_X = 60;
    /** Oberkante der ersten Waffenreihe und Abstand zur zweiten. */
    public static final int AMMO_Y = 29;
    public static final int AMMO_ROW = 31;
    /** Mehr Plaetze brechen in die naechste Reihe um. Das geht nur bei Fahrzeugen mit einer Waffe. */
    public static final int AMMO_COLUMNS = 6;
    public static final int INVENTORY_Y = 124;

    @Nullable
    private final VehicleEntity vehicle;
    private final int vehicleSlots;

    public VehicleMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, inventory.player.level().getEntity(buf.readVarInt()) instanceof VehicleEntity vehicle ? vehicle : null);
    }

    public VehicleMenu(int id, Inventory inventory, @Nullable VehicleEntity vehicle) {
        super(ModMenuTypes.VEHICLE_MENU.get(), id);
        this.vehicle = vehicle;
        if (vehicle == null) {
            // Wiedergaben und sehr ferne Fahrzeuge: ohne Entity bleibt nur das Spielerinventar.
            this.vehicleSlots = 0;
        } else {
            this.vehicleSlots = vehicle.slotCount();
            ModItemStackHandler hold = inventory.player.level().isClientSide
                    ? new ModItemStackHandler.Dummy(this.vehicleSlots) : vehicle.getInventory();
            Container container = new MachineRadarMenu.HandlerContainer(hold);
            addSlot(new VehicleSlot(container, vehicle, VehicleEntity.SLOT_FUEL_IN, FUEL_X, FUEL_IN_Y));
            addSlot(new VehicleSlot(container, vehicle, VehicleEntity.SLOT_FUEL_OUT, FUEL_X, FUEL_OUT_Y));
            for (int weapon = 0; weapon < vehicle.weapons().size(); weapon++) {
                int first = vehicle.firstSlot(weapon);
                for (int i = 0; i < vehicle.weapons().get(weapon).slots(); i++) {
                    addSlot(new VehicleSlot(container, vehicle, first + i, AMMO_X + i % AMMO_COLUMNS * 18,
                            AMMO_Y + weapon * AMMO_ROW + i / AMMO_COLUMNS * 18));
                }
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, INVENTORY_Y + 58));
        }
    }

    private static final class VehicleSlot extends Slot {
        private final VehicleEntity vehicle;
        private final int index;

        VehicleSlot(Container container, VehicleEntity vehicle, int index, int x, int y) {
            super(container, index, x, y);
            this.vehicle = vehicle;
            this.index = index;
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return this.vehicle.accepts(this.index, stack);
        }
    }

    @Nullable
    public VehicleEntity getVehicle() {
        return this.vehicle;
    }

    public int getVehicleSlots() {
        return this.vehicleSlots;
    }

    @Override
    public boolean clickMenuButton(@NotNull Player player, int id) {
        if (this.vehicle == null || id < 0 || id >= this.vehicle.actions().size() || !(player instanceof ServerPlayer server)) {
            return false;
        }
        this.vehicle.action(id, server);
        return true;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return this.vehicle != null && this.vehicle.isReachable(player);
    }

    @Override
    public ItemStack quickMoveStack(@NotNull Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < this.vehicleSlots) {
            if (!moveItemStackTo(stack, this.vehicleSlots, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveIntoVehicle(stack)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    /** Munition zuerst, sonst landet sie im Tankeingang, der jeden Gegenstand nimmt. Einzeln wegen mayPlace. */
    private boolean moveIntoVehicle(ItemStack stack) {
        int before = stack.getCount();
        boolean ammo = false;
        for (int i = VehicleEntity.FIRST_AMMO_SLOT; i < this.vehicleSlots && !stack.isEmpty(); i++) {
            if (this.slots.get(i).mayPlace(stack)) {
                ammo = true;
                moveItemStackTo(stack, i, i + 1, false);
            }
        }
        if (!ammo && this.vehicleSlots > 0) {
            moveItemStackTo(stack, VehicleEntity.SLOT_FUEL_IN, VehicleEntity.SLOT_FUEL_IN + 1, false);
        }
        return stack.getCount() != before;
    }
}

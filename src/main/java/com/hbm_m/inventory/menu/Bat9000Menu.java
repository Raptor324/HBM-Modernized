package com.hbm_m.inventory.menu;

import org.jetbrains.annotations.NotNull;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.api.fluids.FluidItemAccess;
import com.hbm_m.interfaces.IItemFluidIdentifier;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import dev.architectury.fluid.FluidStack;

import com.hbm_m.inventory.ModItemStackHandlerContainer;

import net.minecraft.world.Container;
import com.hbm_m.platform.ModItemStackHandler;

/**
 * Direct clone of {@link MachineFluidTankMenu} for the BAT9000 — identical slot layout and
 * logic, just registered under its own {@link ModMenuTypes#BAT9000_MENU} and validated against
 * {@link ModBlocks#BAT9000}.
 */
@SuppressWarnings("UnstableApiUsage")
public class Bat9000Menu extends AbstractContainerMenu {

    public final MachineFluidTankBlockEntity blockEntity;
    private final ContainerData data;

    private static final int MACHINE_SLOTS = 6;
    private static final int PLAYER_INVENTORY_START = MACHINE_SLOTS;
    private static final int PLAYER_INVENTORY_END = PLAYER_INVENTORY_START + 27;
    private static final int HOTBAR_START = PLAYER_INVENTORY_END;
    private static final int HOTBAR_END = HOTBAR_START + 9;

    public Bat9000Menu(int id, Inventory inv, FriendlyByteBuf extraData) {
        this(id, inv, inv.player.level().getBlockEntity(extraData.readBlockPos()), new SimpleContainerData(6));
    }

    public Bat9000Menu(int id, Inventory inv, BlockEntity entity, ContainerData data) {
        super(ModMenuTypes.BAT9000_MENU.get(), id);
        this.blockEntity = (MachineFluidTankBlockEntity) entity;
        this.data = data;

        // Должно совпадать с getCount() ContainerData в MachineFluidTankBlockEntity
        checkContainerDataCount(data, 6);

        // Слоты машины напрямую через ModItemStackHandler (кросс-платформенно, без Forge SlotItemHandler).
        Container handlerContainer = new ModItemStackHandlerContainer(
                blockEntity != null ? blockEntity.getItemHandler() : new ModItemStackHandler.Dummy(MACHINE_SLOTS),
                blockEntity != null ? blockEntity::setChanged : null);

        this.addSlot(new Slot(handlerContainer, MachineFluidTankBlockEntity.SLOT_ID_IN, 8, 17) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return stack.getItem() instanceof IItemFluidIdentifier;
            }
        });

        this.addSlot(new Slot(handlerContainer, MachineFluidTankBlockEntity.SLOT_ID_OUT, 8, 53) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return false;
            }
        });

        this.addSlot(new Slot(handlerContainer, MachineFluidTankBlockEntity.SLOT_LOAD_IN, 35, 17) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return blockEntity != null && !blockEntity.hasExploded && FluidItemAccess.isFluidContainer(stack);
            }
        });

        this.addSlot(new Slot(handlerContainer, MachineFluidTankBlockEntity.SLOT_LOAD_OUT, 35, 53) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return false;
            }
        });

        this.addSlot(new Slot(handlerContainer, MachineFluidTankBlockEntity.SLOT_UNLOAD_IN, 125, 17) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return blockEntity != null && !blockEntity.hasExploded && FluidItemAccess.isFluidContainer(stack);
            }
        });

        this.addSlot(new Slot(handlerContainer, MachineFluidTankBlockEntity.SLOT_UNLOAD_OUT, 125, 53) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return false;
            }
        });

        addDataSlots(data);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }

        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inv, col, 8 + col * 18, 142));
        }
    }

    public FluidStack getFluid() {
        int amount = this.data.get(0);
        int fluidId = this.data.get(1);

        if (fluidId < 0 || amount <= 0) {
            return FluidStack.empty();
        }

        Fluid fluid = BuiltInRegistries.FLUID.byId(fluidId);
        return FluidStack.create(fluid, (long) amount);
    }

    public int getTankTypeFluidId() {
        return this.data.get(1);
    }

    public Fluid getTankTypeFluid() {
        int id = getTankTypeFluidId();
        if (id < 0) {
            return Fluids.EMPTY;
        }
        Fluid f = BuiltInRegistries.FLUID.byId(id);
        return f != null ? f : Fluids.EMPTY;
    }

    public int getMode() {
        return this.data.get(2);
    }

    public int getPressure() {
        return this.data.get(5);
    }

    @Override
    public ItemStack quickMoveStack(Player playerIn, int index) {
        ItemStack sourceStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            sourceStack = stackInSlot.copy();

            if (index < MACHINE_SLOTS) {
                if (!moveItemStackTo(stackInSlot, PLAYER_INVENTORY_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (stackInSlot.getItem() instanceof IItemFluidIdentifier) {
                    // The ID-in slot is added first, so it is index 0. MACHINE_SLOTS equals
                    // PLAYER_INVENTORY_START, so the old range pointed at the player inventory.
                    if (!moveItemStackTo(stackInSlot, 0, 1, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (FluidItemAccess.isFluidContainer(stackInSlot)) {
                    if (!moveItemStackTo(stackInSlot, MachineFluidTankBlockEntity.SLOT_LOAD_IN, MachineFluidTankBlockEntity.SLOT_LOAD_IN + 1, false)) {
                        if (!moveItemStackTo(stackInSlot, MachineFluidTankBlockEntity.SLOT_UNLOAD_IN, MachineFluidTankBlockEntity.SLOT_UNLOAD_IN + 1, false)) {
                            return ItemStack.EMPTY;
                        }
                    }
                } else {
                    return ItemStack.EMPTY;
                }
            }

            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == sourceStack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(playerIn, stackInSlot);
        }
        return sourceStack;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity, ModBlocks.BAT9000.get());
    }
}

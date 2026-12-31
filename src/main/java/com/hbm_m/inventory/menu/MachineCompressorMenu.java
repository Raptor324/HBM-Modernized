package com.hbm_m.inventory.menu;

import com.hbm_m.api.item.IBatteryItem;
import com.hbm_m.blockentity.machines.MachineCompressorBaseBlockEntity;
import com.hbm_m.interfaces.IItemFluidIdentifier;
import com.hbm_m.platform.ModItemStackHandler;

import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/** Slot coordinates 1:1 from {@code ContainerCompressor} (1.7.10 original): fluid ID (17,72),
 *  battery (152,72), upgrades (52,72) and (70,72). For both compressors (Normal + Compact).
 *
 *  <p>Original GUI slots are vanilla {@code Slot} ({@code isItemValid} = true) - any item
 *  may be manually placed into any of the 4 machine slots. The original's TE-side {@code isItemValidForSlot}
 *  ({@code false}, hopper lock) only applies to automation and, passed through {@code SlotItemHandler.mayPlace},
 *  would block the GUI - hence allowing placement in the slot. */
public class MachineCompressorMenu extends AbstractContainerMenu {

    private final MachineCompressorBaseBlockEntity blockEntity;
    private static final int MACHINE_SLOTS = 4;

    public MachineCompressorMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, getBlockEntity(inv, buf));
    }

    public MachineCompressorMenu(int id, Inventory inv, MachineCompressorBaseBlockEntity be) {
        super(ModMenuTypes.COMPRESSOR_MENU.get(), id);
        this.blockEntity = be;

        var handler = be.getInventory();
        addSlot(machineSlot(handler, MachineCompressorBaseBlockEntity.SLOT_FLUID_ID, 17, 72));
        addSlot(machineSlot(handler, MachineCompressorBaseBlockEntity.SLOT_BATTERY, 152, 72));
        addSlot(machineSlot(handler, MachineCompressorBaseBlockEntity.SLOT_UPGRADE_1, 52, 72));
        addSlot(machineSlot(handler, MachineCompressorBaseBlockEntity.SLOT_UPGRADE_2, 70, 72));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 122 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 180));
        }
    }

    public static MachineCompressorMenu create(int id, Inventory inv, MachineCompressorBaseBlockEntity be) {
        return new MachineCompressorMenu(id, inv, be);
    }

    /** Original: plain vanilla {@code Slot} - mayPlace always true (unfiltered GUI placement). */
    private static Slot machineSlot(ModItemStackHandler handler, int slot, int x, int y) {
        return new SlotItemHandler(handler, slot, x, y) {
            @Override
            public boolean mayPlace(@NotNull ItemStack stack) {
                return true;
            }
        };
    }

    private static MachineCompressorBaseBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof MachineCompressorBaseBlockEntity c) return c;
        throw new MenuBlockEntityMissingException("No MachineCompressorBlockEntity at " + pos);
    }

    public MachineCompressorBaseBlockEntity getBlockEntity() { return blockEntity; }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return result;

        ItemStack stack = slot.getItem();
        result = stack.copy();

        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            // Routing 1:1 {@code ContainerCompressor.transferStackInSlot}: battery -> slot 1,
            // fluid identifier -> slot 0, everything else -> upgrade slots 2..3.
            if (stack.getItem() instanceof IBatteryItem) {
                if (!moveItemStackTo(stack, MachineCompressorBaseBlockEntity.SLOT_BATTERY, MachineCompressorBaseBlockEntity.SLOT_BATTERY + 1, false))
                    return ItemStack.EMPTY;
            } else if (stack.getItem() instanceof IItemFluidIdentifier) {
                if (!moveItemStackTo(stack, MachineCompressorBaseBlockEntity.SLOT_FLUID_ID, MachineCompressorBaseBlockEntity.SLOT_FLUID_ID + 1, false))
                    return ItemStack.EMPTY;
            } else {
                if (!moveItemStackTo(stack, MachineCompressorBaseBlockEntity.SLOT_UPGRADE_1, MachineCompressorBaseBlockEntity.SLOT_UPGRADE_2 + 1, false))
                    return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return result;
    }
}

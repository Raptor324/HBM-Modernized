package com.hbm_m.inventory.menu;

import com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity;
import com.hbm_m.platform.ModItemStackHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.SlotItemHandler;

/** Menue der PL-5000: Werkzeug, Rohmaterial, Fertigteil, Batterie, zwei Aufwertungen. */
public class MachinePunchLaserMenu extends AbstractContainerMenu {

    private static final int MACHINE_SLOTS = MachinePunchLaserBlockEntity.SLOTS;

    private final MachinePunchLaserBlockEntity blockEntity;

    public MachinePunchLaserMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, getBlockEntity(inv, buf));
    }

    public MachinePunchLaserMenu(int id, Inventory inv, MachinePunchLaserBlockEntity be) {
        super(ModMenuTypes.PUNCH_LASER_MENU.get(), id);
        this.blockEntity = be;

        var handler = be != null ? be.getItemHandler() : new ModItemStackHandler.Dummy(MACHINE_SLOTS);
        addSlot(new SlotItemHandler(handler, MachinePunchLaserBlockEntity.SLOT_TOOL, 62, 18));
        addSlot(new SlotItemHandler(handler, MachinePunchLaserBlockEntity.SLOT_IN, 62, 45));
        addSlot(new SlotItemHandler(handler, MachinePunchLaserBlockEntity.SLOT_OUT, 125, 45) {
            @Override public boolean mayPlace(ItemStack s) { return false; }
        });
        addSlot(new SlotItemHandler(handler, MachinePunchLaserBlockEntity.SLOT_BAT, 152, 90));
        addSlot(new SlotItemHandler(handler, MachinePunchLaserBlockEntity.SLOT_UPG1, 89, 90));
        addSlot(new SlotItemHandler(handler, MachinePunchLaserBlockEntity.SLOT_UPG2, 107, 90));

        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 122 + row * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, col, 8 + col * 18, 180));
    }

    private static MachinePunchLaserBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof MachinePunchLaserBlockEntity p) return p;
        if (inv.player.level().isClientSide) return null;
        throw new MenuBlockEntityMissingException("No MachinePunchLaserBlockEntity at " + pos);
    }

    public MachinePunchLaserBlockEntity getBlockEntity() { return blockEntity; }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null && MenuReach.stillValid(player, blockEntity);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();

        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            // Batterie, Aufwertungen, Werkzeug, dann Rohmaterial (Slot-Gueltigkeit entscheidet)
            if (!moveItemStackTo(stack, 3, 4, false)
                    && !moveItemStackTo(stack, 4, 6, false)
                    && !moveItemStackTo(stack, 0, 1, false)
                    && !moveItemStackTo(stack, 1, 2, false))
                return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return result;
    }
}

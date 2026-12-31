package com.hbm_m.inventory.menu;

import com.hbm_m.blockentity.bomb.NukeThinManBlockEntity;
import com.hbm_m.inventory.ModItemStackHandlerContainer;
import com.hbm_m.platform.ModItemStackHandler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public class NukeThinManMenu extends AbstractContainerMenu {

    public static final int SLOT_Y = 62;
    private static final int[] SLOT_X = { 8, 28, 62, 80, 98, 116, 134, 152 };

    public final NukeThinManBlockEntity be;

    public NukeThinManMenu(int id, Inventory playerInv, FriendlyByteBuf extraData) {
        this(id, playerInv, getBlockEntity(playerInv, extraData));
    }

    private static NukeThinManBlockEntity getBlockEntity(Inventory playerInv, FriendlyByteBuf extraData) {
        if (extraData == null) return null;
        BlockEntity blockEntity = playerInv.player.level().getBlockEntity(extraData.readBlockPos());
        if (blockEntity instanceof NukeThinManBlockEntity tile) return tile;
        // May be missing on the client (Flashback replay); on the server that is a real bug
        if (playerInv.player.level().isClientSide) return null;
        throw new MenuBlockEntityMissingException("BlockEntity is not a NukeThinManBlockEntity");
    }

    public NukeThinManMenu(int id, Inventory inventory, NukeThinManBlockEntity blockEntity) {
        super(ModMenuTypes.NUKE_THIN_MAN_MENU.get(), id);
        this.be = blockEntity;

        var container = this.be != null
                ? this.be
                : new ModItemStackHandlerContainer(new ModItemStackHandler.Dummy(NukeThinManBlockEntity.SLOT_COUNT), () -> {});

        for (int slot = 0; slot < NukeThinManBlockEntity.SLOT_COUNT; slot++) {
            final int index = slot;
            addSlot(new Slot(container, index, SLOT_X[index], SLOT_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) { return be != null && be.canPlaceItem(index, stack); }
            });
        }

        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 9; x++) {
                addSlot(new Slot(inventory, x + y * 9 + 9, 8 + x * 18, 122 + y * 18));
            }
        }
        for (int x = 0; x < 9; x++) {
            addSlot(new Slot(inventory, x, 8 + x * 18, 180));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return be != null && be.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int bombSlots = NukeThinManBlockEntity.SLOT_COUNT;

        if (index < bombSlots) {
            if (!moveItemStackTo(stack, bombSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, bombSlots, false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }
}

package com.hbm_m.inventory.menu;

import com.hbm_m.blockentity.machines.MachineCoreReceiverBlockEntity;
import com.hbm_m.lib.RefStrings;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Port of {@code ContainerCoreReceiver} (1.7.10 original). The original has no machine-owned
 * slots at all (the Core Receiver has no ItemHandler interaction, only laser energy reception
 * and a cryogel tank) - only player inventory + hotbar are registered, with exact original
 * coordinates (inventory at y=84, hotbar at y=142).
 * <p>
 * Although the modernized {@link MachineCoreReceiverBlockEntity} inherits a 4-slot ItemHandler
 * from {@code BaseMachineBlockEntity}, it is marked invalid everywhere ({@code isItemValidForSlot}
 * always returns {@code false}) and no equivalent exists in the original - therefore slots are
 * intentionally omitted to stay 1:1 with the original.
 */
public class MachineCoreReceiverMenu extends AbstractContainerMenu {

    private final MachineCoreReceiverBlockEntity blockEntity;

    public MachineCoreReceiverMenu(int id, Inventory inventory, FriendlyByteBuf extraData) {
        this(id, inventory, getBlockEntity(inventory, extraData));
    }

    public MachineCoreReceiverMenu(int id, Inventory inventory, MachineCoreReceiverBlockEntity blockEntity) {
        super(ModMenuTypes.CORE_RECEIVER_MENU.get(), id);
        this.blockEntity = blockEntity;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }

        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
    }

    public static MachineCoreReceiverMenu create(int id, Inventory inventory, MachineCoreReceiverBlockEntity blockEntity) {
        return new MachineCoreReceiverMenu(id, inventory, blockEntity);
    }

    private static MachineCoreReceiverBlockEntity getBlockEntity(Inventory inventory, FriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        if (blockEntity instanceof MachineCoreReceiverBlockEntity coreReceiverBlockEntity) {
            return coreReceiverBlockEntity;
        }
        throw new MenuBlockEntityMissingException("No MachineCoreReceiverBlockEntity found at " + pos + " for menu " + RefStrings.MODID + ":core_receiver_menu");
    }

    public MachineCoreReceiverBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // Original: transferStackInSlot always returns null - there are no machine-owned slots
        // to move items into or out of.
        return ItemStack.EMPTY;
    }
}

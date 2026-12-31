package com.hbm_m.inventory.menu;

import com.hbm_m.blockentity.machines.MachineCoreEmitterBlockEntity;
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
 * Port of {@code ContainerCoreEmitter} (1.7.10). The original has only player inventory slots
 * (no machine slots) - {@code transferStackInSlot} in the original is effectively a no-op
 * (always returns {@code null}/nothing). The modernized {@link MachineCoreEmitterBlockEntity}
 * likewise has no usable item slots ({@code isItemValidForSlot} always returns {@code false}),
 * hence 1:1 port without machine slots.
 */
public class MachineCoreEmitterMenu extends AbstractContainerMenu {

    private final MachineCoreEmitterBlockEntity blockEntity;

    public MachineCoreEmitterMenu(int id, Inventory inventory, FriendlyByteBuf extraData) {
        this(id, inventory, getBlockEntity(inventory, extraData));
    }

    public MachineCoreEmitterMenu(int id, Inventory inventory, MachineCoreEmitterBlockEntity blockEntity) {
        super(ModMenuTypes.CORE_EMITTER_MENU.get(), id);
        this.blockEntity = blockEntity;

        // Original: 3x9 main player inventory at y=84, then hotbar at y=142 (no machine slots).
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }

        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
    }

    public static MachineCoreEmitterMenu create(int id, Inventory inventory, MachineCoreEmitterBlockEntity blockEntity) {
        return new MachineCoreEmitterMenu(id, inventory, blockEntity);
    }

    private static MachineCoreEmitterBlockEntity getBlockEntity(Inventory inventory, FriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        if (blockEntity instanceof MachineCoreEmitterBlockEntity coreEmitterBlockEntity) {
            return coreEmitterBlockEntity;
        }
        throw new MenuBlockEntityMissingException("No MachineCoreEmitterBlockEntity found at " + pos + " for menu " + RefStrings.MODID + ":core_emitter_menu");
    }

    public MachineCoreEmitterBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // Original transferStackInSlot is a no-op (no machine slots to move items into/out of).
        return ItemStack.EMPTY;
    }
}

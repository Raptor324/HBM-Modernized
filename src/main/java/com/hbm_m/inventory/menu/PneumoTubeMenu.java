package com.hbm_m.inventory.menu;

import com.hbm_m.blockentity.network.pneumatic.PneumoTubeBlockEntity;
import com.hbm_m.inventory.ModItemStackHandlerContainer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.hbm_m.platform.ModItemStackHandler;

/**
 * 1:1 port of {@code ContainerPneumoTube} (1.7.10). The fifteen filter slots are arranged as 5×3
 * at (35, 17), the player inventory at (8, 103), and the hotbar at 161.
 *
 * <p>The filter slots are <b>phantom slots</b>: the item stays in the hand, and only a pattern
 * is stored. Right-clicking an occupied pattern cycles its match mode (exact / wildcard / tag),
 * while left-clicking sets or clears it.</p>
 */
public class PneumoTubeMenu extends AbstractContainerMenu {

    private static final int FILTER_SLOTS = PneumoTubeBlockEntity.FILTER_SLOTS;

    private final PneumoTubeBlockEntity blockEntity;

    public PneumoTubeMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
        this(id, inv, getBlockEntity(inv, extraData));
    }

    public PneumoTubeMenu(int id, Inventory inv, PneumoTubeBlockEntity blockEntity) {
        super(ModMenuTypes.PNEUMO_TUBE_MENU.get(), id);
        this.blockEntity = blockEntity;

        var container = new ModItemStackHandlerContainer(blockEntity.getInventory(), blockEntity::setChanged);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 5; col++) {
                int index = row * 5 + col;
                this.addSlot(new Slot(container, index, 35 + col * 18, 17 + row * 18) {
                    @Override
                    public void set(ItemStack stack) {
                        super.set(stack);
                        blockEntity.getMatcher().initPattern(index, stack);
                    }

                    /** Pattern slot: the item remains with the player. */
                    @Override
                    public boolean mayPickup(Player player) {
                        return false;
                    }
                });
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, 103 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inv, col, 8 + col * 18, 161));
        }
    }

    private static PneumoTubeBlockEntity getBlockEntity(Inventory inv, FriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof PneumoTubeBlockEntity tube) return tube;
        throw new IllegalStateException("No PneumoTubeBlockEntity at " + pos);
    }

    public PneumoTubeBlockEntity getBlockEntity() { return blockEntity; }

    /** 1:1 port of {@code slotClick} for the pattern slots. */
    @Override
    public void clicked(int index, int button, ClickType clickType, Player player) {
        if (index < 0 || index >= FILTER_SLOTS) {
            super.clicked(index, button, clickType, player);
            return;
        }

        Slot slot = this.slots.get(index);

        // Right-click on an occupied pattern: cycle match mode.
        if (button == 1 && clickType == ClickType.PICKUP && slot.hasItem()) {
            blockEntity.nextFilterMode(index);
            return;
        }

        // Otherwise: set the pattern to what the player is holding (a copy, not the
        // item itself) - or clear it if the hand is empty.
        ItemStack held = getCarried();
        ItemStack template = held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1);
        slot.set(template);
        blockEntity.setChanged();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // Original: {@code transferStackInSlot} always returns null - stack transfer is not supported.
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }
}

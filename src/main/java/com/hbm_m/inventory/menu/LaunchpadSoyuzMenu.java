package com.hbm_m.inventory.menu;

import com.hbm_m.api.item.IDesignatorItem;
import com.hbm_m.blockentity.machines.LaunchpadSoyuzBlockEntity;
import com.hbm_m.inventory.ModItemStackHandlerContainer;
import com.hbm_m.item.ISatChip;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.special.ItemSoyuz;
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
 * 1:1 {@code ContainerLaunchpadSoyuz}: Rakete (98,80), Zielgeraet (80,80), Satellit (98,26), Landemodul (80,26),
 * Kerosin rein/raus (152,98/116), Sauerstoff rein/raus (170,98/116), Batterie (134,98), 3x6 Frachtslots links,
 * Spielerinventar ab (17,162).
 */
public class LaunchpadSoyuzMenu extends AbstractContainerMenu {

    private static final int MACHINE_SLOT_COUNT = LaunchpadSoyuzBlockEntity.SLOT_COUNT;
    private static final int PLAYER_INV_START = MACHINE_SLOT_COUNT;
    private static final int PLAYER_INV_END = MACHINE_SLOT_COUNT + 36;

    private final LaunchpadSoyuzBlockEntity blockEntity;

    public LaunchpadSoyuzMenu(int id, Inventory inventory, FriendlyByteBuf extraData) {
        this(id, inventory, getBlockEntity(inventory, extraData));
    }

    public LaunchpadSoyuzMenu(int id, Inventory inventory, LaunchpadSoyuzBlockEntity blockEntity) {
        super(ModMenuTypes.LAUNCHPAD_SOYUZ_MENU.get(), id);
        this.blockEntity = blockEntity;

        var handler = blockEntity.getInventory();
        var container = new ModItemStackHandlerContainer(handler, blockEntity::setChanged);

        int[][] pos = { { 98, 80 }, { 80, 80 }, { 98, 26 }, { 80, 26 }, { 152, 98 }, { 152, 116 }, { 170, 98 }, { 170, 116 }, { 134, 98 } };
        for (int i = 0; i < pos.length; i++) addMachineSlot(container, handler, i, pos[i][0], pos[i][1]);

        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 6; j++) {
                addMachineSlot(container, handler, j + i * 6 + 9, 44 - i * 18, 26 + j * 18);
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 17 + col * 18, 162 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 17 + col * 18, 220));
        }
    }

    private void addMachineSlot(ModItemStackHandlerContainer container, com.hbm_m.platform.ModItemStackHandler handler, int s, int x, int y) {
        this.addSlot(new Slot(container, s, x, y) {
            @Override public boolean mayPlace(ItemStack stack) { return handler.isItemValid(s, stack); }
        });
    }

    private static LaunchpadSoyuzBlockEntity getBlockEntity(Inventory inventory, FriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        if (blockEntity instanceof LaunchpadSoyuzBlockEntity pad) {
            return pad;
        }
        throw new IllegalStateException("No LaunchpadSoyuzBlockEntity found at " + pos + " for menu " + RefStrings.MODID + ":launchpad_soyuz_menu");
    }

    public LaunchpadSoyuzBlockEntity getBlockEntity() {
        return blockEntity;
    }

    /** Original {@code getUseRange}: 50 Bloecke. */
    @Override
    public boolean stillValid(Player player) {
        return MultiblockMenuReach.stillValidCore(blockEntity, player, 50.0D * 50.0D);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            result = slotStack.copy();

            if (index < MACHINE_SLOT_COUNT) {
                if (!this.moveItemStackTo(slotStack, PLAYER_INV_START, PLAYER_INV_END, true)) return ItemStack.EMPTY;
            } else {
                boolean battery = com.hbm_m.api.energy.ItemEnergyAccess.getHbmProvider(slotStack).isPresent();
                if (slotStack.getItem() instanceof ItemSoyuz) {
                    if (!this.moveItemStackTo(slotStack, 0, 1, false)) return ItemStack.EMPTY;
                } else if (slotStack.getItem() instanceof IDesignatorItem) {
                    if (!this.moveItemStackTo(slotStack, 1, 2, false)) return ItemStack.EMPTY;
                } else if (slotStack.getItem() instanceof ISatChip && !blockEntity.cargoMode) {
                    if (!this.moveItemStackTo(slotStack, 2, 3, false)) return ItemStack.EMPTY;
                } else if (slotStack.is(ModItems.MISSILE_SOYUZ_LANDER.get()) && !blockEntity.cargoMode) {
                    if (!this.moveItemStackTo(slotStack, 3, 4, false)) return ItemStack.EMPTY;
                } else if (battery) {
                    if (!this.moveItemStackTo(slotStack, 8, 9, false)) return ItemStack.EMPTY;
                } else if (blockEntity.cargoMode) {
                    if (!this.moveItemStackTo(slotStack, 9, MACHINE_SLOT_COUNT, false)) return ItemStack.EMPTY;
                } else {
                    if (!this.moveItemStackTo(slotStack, 4, 5, false) && !this.moveItemStackTo(slotStack, 6, 7, false)) return ItemStack.EMPTY;
                }
            }

            if (slotStack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();

            if (slotStack.getCount() == result.getCount()) return ItemStack.EMPTY;
            slot.onTake(player, slotStack);
        }
        return result;
    }
}

package com.hbm_m.inventory.menu;

import com.hbm_m.api.energy.ItemEnergyAccess;
import com.hbm_m.blockentity.machines.MachineAutocrafterBlockEntity;
import com.hbm_m.inventory.ModItemStackHandlerContainer;
import com.hbm_m.lib.RefStrings;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.hbm_m.platform.ModItemStackHandler;

public class MachineAutocrafterMenu extends AbstractContainerMenu {

    private final MachineAutocrafterBlockEntity blockEntity;

    private static final int SLOT_OUTPUT = MachineAutocrafterBlockEntity.SLOT_OUTPUT;
    private static final int SLOT_BATTERY = MachineAutocrafterBlockEntity.SLOT_BATTERY;
    private static final int MACHINE_SLOT_COUNT = 21; // 9 template + preview + 9 working grid + output + battery
    private static final int PLAYER_INV_START = MACHINE_SLOT_COUNT;
    private static final int PLAYER_INV_END = MACHINE_SLOT_COUNT + 36;

    public MachineAutocrafterMenu(int id, Inventory inventory, FriendlyByteBuf extraData) {
        this(id, inventory, getBlockEntity(inventory, extraData));
    }

    public MachineAutocrafterMenu(int id, Inventory inventory, MachineAutocrafterBlockEntity blockEntity) {
        super(ModMenuTypes.AUTOCRAFTER_MENU.get(), id);
        this.blockEntity = blockEntity;

        var container = new ModItemStackHandlerContainer(blockEntity.getInventory(), blockEntity::setChanged);

        // 1:1 from {@code ContainerAutocrafter}: pattern on top at (44, 22).
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.addSlot(new PatternSlot(container,
                        MachineAutocrafterBlockEntity.TEMPLATE_START + row * 3 + col,
                        44 + col * 18, 22 + row * 18));
            }
        }

        // Pattern preview at (116, 40) - only shows what would be crafted.
        this.addSlot(new PatternSlot(container, MachineAutocrafterBlockEntity.SLOT_TEMPLATE_RESULT, 116, 40));

        // Below it, the crafting grid at (44, 86).
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.addSlot(new Slot(container,
                        MachineAutocrafterBlockEntity.RECIPE_START + row * 3 + col,
                        44 + col * 18, 86 + row * 18));
            }
        }

        this.addSlot(new Slot(container, SLOT_OUTPUT, 116, 104) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false; // Extraction only - filled by the machine.
            }
        });

        this.addSlot(new Slot(container, SLOT_BATTERY, 17, 99) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return isEnergyItem(stack);
            }
        });

        int playerInvX = 8;
        int playerInvY = 158;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, playerInvX + col * 18, playerInvY + row * 18));
            }
        }
        int hotbarY = playerInvY + 58;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, playerInvX + col * 18, hotbarY));
        }
    }

    /**
     * 1:1 port of {@code slotClick}: the ten upper slots behave differently from regular slots.
     *
     * <p>Right-clicking an occupied pattern slot cycles its filter; right-clicking the preview
     * cycles to the next matching recipe. Any other click places a <b>copy</b> of the held item
     * into the slot without taking anything from the player - allowing patterns to be defined
     * without spending material.</p>
     */
    @Override
    public void clicked(int index, int button, net.minecraft.world.inventory.ClickType clickType, Player player) {
        int templateEnd = MachineAutocrafterBlockEntity.TEMPLATE_START + MachineAutocrafterBlockEntity.GRID_SIZE;

        if (index < 0 || index > MachineAutocrafterBlockEntity.SLOT_TEMPLATE_RESULT) {
            super.clicked(index, button, clickType, player);
            return;
        }

        Slot slot = getSlot(index);

        // The preview itself accepts nothing - right-click only cycles to the next recipe.
        if (index == MachineAutocrafterBlockEntity.SLOT_TEMPLATE_RESULT) {
            if (button == 1 && clickType == net.minecraft.world.inventory.ClickType.PICKUP && slot.hasItem()) {
                blockEntity.nextTemplate();
            }
            return;
        }

        if (index >= templateEnd) {
            super.clicked(index, button, clickType, player);
            return;
        }

        if (button == 1 && clickType == net.minecraft.world.inventory.ClickType.PICKUP && slot.hasItem()) {
            blockEntity.nextMode(index - MachineAutocrafterBlockEntity.TEMPLATE_START);
            return;
        }

        // Copy of held item as pattern - the player keeps their stack.
        ItemStack held = getCarried();
        ItemStack pattern = held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1);
        slot.set(pattern);

        int filterIndex = index - MachineAutocrafterBlockEntity.TEMPLATE_START;
        blockEntity.getMatcher().initPattern(filterIndex, pattern);
        blockEntity.updateTemplateGrid();
    }

    /**
     * 1:1 port of {@code SlotPattern}: a pattern slot holds a copy of what is required.
     * It accepts it on placement without consuming the player's stack,
     * and yields nothing when taken out.
     */
    private static class PatternSlot extends Slot {

        PatternSlot(net.minecraft.world.Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    private static boolean isEnergyItem(ItemStack stack) {
        return ItemEnergyAccess.isEnergySource(stack);
    }

    private static MachineAutocrafterBlockEntity getBlockEntity(Inventory inventory, FriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        BlockEntity blockEntity = inventory.player.level().getBlockEntity(pos);
        if (blockEntity instanceof MachineAutocrafterBlockEntity autocrafter) {
            return autocrafter;
        }
        throw new MenuBlockEntityMissingException("No MachineAutocrafterBlockEntity found at " + pos + " for menu " + RefStrings.MODID + ":autocrafter_menu");
    }

    public MachineAutocrafterBlockEntity getBlockEntity() {
        return blockEntity;
    }

    @Override
    public boolean stillValid(Player player) {
        return MenuReach.stillValid(player, blockEntity);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            result = slotStack.copy();

            if (index < MACHINE_SLOT_COUNT) {
                if (!this.moveItemStackTo(slotStack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                boolean isEnergySource = isEnergyItem(slotStack);
                if (isEnergySource) {
                    if (!this.moveItemStackTo(slotStack, SLOT_BATTERY, SLOT_BATTERY + 1, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(slotStack,
                        MachineAutocrafterBlockEntity.RECIPE_START,
                        MachineAutocrafterBlockEntity.RECIPE_START + MachineAutocrafterBlockEntity.GRID_SIZE, false)) {
                    // Only into the crafting grid (10-18) - the pattern (0-8) is a ghost slot and
                    // accepts nothing via Shift-click (see isItemValidForSlot in BlockEntity).
                    return ItemStack.EMPTY;
                }
            }

            if (slotStack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (slotStack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, slotStack);
        }
        return result;
    }
}

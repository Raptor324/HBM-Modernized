package com.hbm_m.inventory.menu;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.MachinePressBlockEntity;
import com.hbm_m.inventory.ModItemStackHandlerContainer;
import com.hbm_m.item.industrial.ItemStamp;
import com.hbm_m.item.ModItems;
import com.hbm_m.main.MainRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.hbm_m.platform.ModItemStackHandler;

public class MachinePressMenu extends AbstractContainerMenu {

    public final MachinePressBlockEntity blockEntity;
    private final Level level;
    private final ContainerData data;

    public MachinePressMenu(int containerId, Inventory inv, FriendlyByteBuf extraData) {
        this(containerId, inv, inv.player.level().getBlockEntity(extraData.readBlockPos()), new SimpleContainerData(9));
    }

    public MachinePressMenu(int containerId, Inventory inv, BlockEntity entity, ContainerData data) {
        super(ModMenuTypes.PRESS_MENU.get(), containerId);
        checkContainerSize(inv, 4);
        blockEntity = ((MachinePressBlockEntity) entity);
        this.level = inv.player.level();
        this.data = data;

        addPlayerInventory(inv);
        addPlayerHotbar(inv);

        var handler = this.blockEntity.getInventory();
        var container = new ModItemStackHandlerContainer(handler, this.blockEntity::setChanged);
        this.addSlot(new FuelSlot(container, 0, 26, 53));
        this.addSlot(new StampSlot(container, 1, 80, 17));
        this.addSlot(new MaterialSlot(container, 2, 80, 53));
        this.addSlot(new OutputSlot(container, 3, 140, 35));
        // Original: Extra Storage (Slots 4-12) unter der Presse - das BE (SLOT_COUNT = 13) hat
        // immer alle 13 Slots, also werden sie bedingungslos gespiegelt.
        for (int i = 0; i < 9; i++) {
            this.addSlot(new Slot(container, 4 + i, 8 + i * 18, 84));
        }

        addDataSlots(data);
    }

    // Методы доступа к данным (как в 1.7.10)
    public int getPress() {
        return this.data.get(0);
    }

    public int getMaxPress() {
        return this.data.get(1);
    }

    public int getBurnTime() {
        return this.data.get(2);
    }

    public int getFuelPerOperation() {
        return this.data.get(3);
    }

    public int getSpeed() {
        return this.data.get(4);
    }

    public int getMaxSpeed() {
        return this.data.get(5);
    }

    public int getHeatState() {
        return this.data.get(6);
    }

    public int getPressPosition() {
        return this.data.get(7);
    }

    public boolean isRetracting() {
        return this.data.get(8) == 1;
    }

    // Методы состояния
    public boolean isCrafting() {
        return getPress() > 0 || isRetracting();
    }

    public boolean isHeated() {
        return getBurnTime() >= getFuelPerOperation();
    }

    public boolean isBurning() {
        return getBurnTime() >= 20;
    }

    private static final int HOTBAR_SLOT_COUNT = 9;
    private static final int PLAYER_INVENTORY_ROW_COUNT = 3;
    private static final int PLAYER_INVENTORY_COLUMN_COUNT = 9;
    private static final int PLAYER_INVENTORY_SLOT_COUNT = PLAYER_INVENTORY_COLUMN_COUNT * PLAYER_INVENTORY_ROW_COUNT;
    private static final int VANILLA_SLOT_COUNT = HOTBAR_SLOT_COUNT + PLAYER_INVENTORY_SLOT_COUNT;
    private static final int VANILLA_FIRST_SLOT_INDEX = 0;
    private static final int TE_INVENTORY_FIRST_SLOT_INDEX = VANILLA_FIRST_SLOT_INDEX + VANILLA_SLOT_COUNT;
    /** BE inventory layout (MachinePressBlockEntity SLOT_COUNT = 13): fuel, stamp, material and
     * output plus the 9 "Extra Storage" slots 4-12 under the press. */
    private static final int TE_INVENTORY_SLOT_COUNT = 13;
    /** Fuel, stamp and material; the output sits between them and the storage row and must stay
     * out of the insert range - vanilla moveItemStackTo ignores mayPlace when merging. */
    private static final int TE_INSERTABLE_SLOT_COUNT = 3;
    /** First of the 9 storage slots behind the output slot (BE slots 4-12). */
    private static final int TE_STORAGE_FIRST_SLOT = 4;

    @Override
    public ItemStack quickMoveStack(Player playerIn, int index) {
        Slot sourceSlot = slots.get(index);
        if (sourceSlot == null || !sourceSlot.hasItem()) return ItemStack.EMPTY;

        ItemStack sourceStack = sourceSlot.getItem();
        ItemStack copyOfSourceStack = sourceStack.copy();

        if (index < VANILLA_FIRST_SLOT_INDEX + VANILLA_SLOT_COUNT) {
            boolean moved;
            if (isFuelItem(sourceStack)) {
                moved = moveItemStackTo(sourceStack, TE_INVENTORY_FIRST_SLOT_INDEX,
                        TE_INVENTORY_FIRST_SLOT_INDEX + 1, false);
            } else if (isStampItem(sourceStack)) {
                moved = moveItemStackTo(sourceStack, TE_INVENTORY_FIRST_SLOT_INDEX + 1,
                        TE_INVENTORY_FIRST_SLOT_INDEX + 2, false);
            } else {
                moved = moveItemStackTo(sourceStack, TE_INVENTORY_FIRST_SLOT_INDEX + 2,
                        TE_INVENTORY_FIRST_SLOT_INDEX + 3, false);
            }
            if (!moved && !moveItemStackTo(sourceStack, TE_INVENTORY_FIRST_SLOT_INDEX + TE_STORAGE_FIRST_SLOT,
                    TE_INVENTORY_FIRST_SLOT_INDEX + TE_INVENTORY_SLOT_COUNT, false)) {
                return ItemStack.EMPTY;
            }
        } else if (index < TE_INVENTORY_FIRST_SLOT_INDEX + TE_INVENTORY_SLOT_COUNT) {
            if (!moveItemStackTo(sourceStack, VANILLA_FIRST_SLOT_INDEX, VANILLA_FIRST_SLOT_INDEX + VANILLA_SLOT_COUNT, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            MainRegistry.LOGGER.debug("Invalid slotIndex:" + index);
            return ItemStack.EMPTY;
        }

        if (sourceStack.getCount() == 0) {
            sourceSlot.set(ItemStack.EMPTY);
        } else {
            sourceSlot.setChanged();
        }

        sourceSlot.onTake(playerIn, sourceStack);
        return copyOfSourceStack;
    }

    @Override
    public boolean stillValid(Player player) {
        // audit13: Original isUseableByPlayer (<= 128 zur Kernmitte) oder Huelle <= 64; Vanilla 64 schloss die GUI an grossen Maschinen
        return MultiblockMenuReach.stillValidCore(blockEntity, player, 128.0D);
    }

    private void addPlayerInventory(Inventory playerInventory) {
        for (int i = 0; i < 3; ++i) {
            for (int l = 0; l < 9; ++l) {
                this.addSlot(new Slot(playerInventory, l + i * 9 + 9, 8 + l * 18, 132 + i * 18));
            }
        }
    }

    private void addPlayerHotbar(Inventory playerInventory) {
        for (int i = 0; i < 9; ++i) {
            this.addSlot(new Slot(playerInventory, i, 8 + i * 18, 190));
        }
    }

    private static boolean isFuelItem(ItemStack stack) {
        if (isStampItem(stack)) return false;
        return stack.is(ModItems.LIGNITE.get()) || com.hbm_m.platform.ItemHooks.getFuelBurnTime(stack) > 0;
    }

    private static boolean isStampItem(ItemStack stack) {
        return stack.getItem() instanceof ItemStamp || stack.getItem().toString().contains("stamp");
    }

    // Слоты с ограничениями
    private static class FuelSlot extends Slot {
        public FuelSlot(net.minecraft.world.Container itemHandler, int index, int xPosition, int yPosition) {
            super(itemHandler, index, xPosition, yPosition);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isFuelItem(stack);
        }
    }

    private static class StampSlot extends Slot {
        public StampSlot(net.minecraft.world.Container itemHandler, int index, int xPosition, int yPosition) {
            super(itemHandler, index, xPosition, yPosition);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isStampItem(stack);
        }
    }

    private static class MaterialSlot extends Slot {
        public MaterialSlot(net.minecraft.world.Container itemHandler, int index, int xPosition, int yPosition) {
            super(itemHandler, index, xPosition, yPosition);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return true;
        }
    }

    private static class OutputSlot extends Slot {
        public OutputSlot(net.minecraft.world.Container itemHandler, int index, int xPosition, int yPosition) {
            super(itemHandler, index, xPosition, yPosition);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
package com.hbm_m.blockentity.network.pneumatic;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.PneumoStorageImporterMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityPneumoStorageImporter} (1.7.10): input into the storage network.
 *
 * <p>Nine slots into which everything meant for storage is inserted - manually or via a pipe.
 * Every tick the device tries to push its contents into the network.</p>
 *
 * <p>If nothing fits right now, the affected slot sleeps for one hundred ticks instead of
 * retrying every tick. When an item is inserted manually, it wakes up immediately -
 * therefore insertion resets the delay to a single tick.</p>
 */
public class PneumoStorageImporterBlockEntity extends PneumaticMachineBlockEntity {

    public static final int INVENTORY_SIZE = 9;
    /** Original: {@code this.delay[i] = 100} after a failed attempt. */
    private static final int RETRY_DELAY = 100;

    private final int[] delay = new int[INVENTORY_SIZE];

    public PneumoStorageImporterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PNEUMO_STORAGE_IMPORTER_BE.get(), pos, state, INVENTORY_SIZE);
    }

    /** Original: {@code setInventorySlotContents} wakes the slot up immediately. */
    public void wakeSlot(int index) {
        if (index >= 0 && index < delay.length) delay[index] = Math.max(delay[index], 1);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PneumoStorageImporterBlockEntity be) {
        if (level.isClientSide()) return;

        be.tickNetwork(level, pos);

        if (be.cache == null || be.cache.hasExpired) return;

        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (be.delay[i] > 0) {
                be.delay[i]--;
                continue;
            }

            ItemStack stack = be.getInventory().getStackInSlot(i);
            if (stack.isEmpty()) continue;

            int leftover = (int) be.cache.addItemsAndReturnQuantity(stack, stack.getCount());

            if (leftover == stack.getCount()) {
                be.delay[i] = RETRY_DELAY;
            } else {
                stack.shrink(stack.getCount() - leftover);
                be.setChanged();
            }
        }
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

    @Override
    protected void writeNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.writeNbtData(tag, registries);
        tag.putIntArray("delay", delay);
    }

    @Override
    protected void readNbtData(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.readNbtData(tag, registries);
        int[] stored = tag.getIntArray("delay");
        if (stored.length == INVENTORY_SIZE) System.arraycopy(stored, 0, delay, 0, INVENTORY_SIZE);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.pneumatic_storage_importer");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new PneumoStorageImporterMenu(id, inv, this);
    }
    /** Original {@code ISidedInventory}: slots {0-8}; everything in, nothing out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(0, 8); }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return true; }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return false; }
        };
    }
}

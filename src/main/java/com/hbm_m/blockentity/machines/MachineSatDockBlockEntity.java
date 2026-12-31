package com.hbm_m.blockentity.machines;

import com.hbm_m.platform.StackNbt;

import java.util.List;

import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.entity.missile.EntityMinerRocket;
import com.hbm_m.explosion.ExplosionNukeSmall;
import com.hbm_m.item.ISatChip;
import com.hbm_m.satellite.Satellite;
import com.hbm_m.satellite.SatelliteManager;
import com.hbm_m.satellite.SatelliteMiner;
import com.hbm_m.satellite.SatellitePools;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1:1 {@code TileEntityMachineSatDock}: with a mining satellite chip in slot 15, an {@link EntityMinerRocket} lands
 * every 10 minutes (real time, via {@code System.currentTimeMillis} as in the original); when unloading,
 * 10-15 rolls from the cargo pool go into slots 0-14, which are ejected into containers two blocks away.
 * A rocket with a foreign frequency explodes as a mini-nuke.
 */
public class MachineSatDockBlockEntity extends BaseMachineBlockEntity {

    public static final int SLOT_CHIP = 15;

    public MachineSatDockBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SAT_DOCK_BE.get(), pos, state, 16, 0L, 0L, 0L);
    }

    public ItemStack slot(int i) {
        return inventory.getStackInSlot(i);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineSatDockBlockEntity be) {
        if (level instanceof ServerLevel server) be.updateEntity(server);
    }

    private void updateEntity(ServerLevel world) {
        int x = worldPosition.getX(), y = worldPosition.getY(), z = worldPosition.getZ();
        SatelliteManager data = SatelliteManager.get(world, x, z);

        // Original (newer TileEntityMachineSatDock): request ready cargo once per second with satellite chip
        long time = world.getGameTime() + worldPosition.asLong();
        if (time % 20 == 0 && slot(SLOT_CHIP).is(com.hbm_m.item.ModItems.SAT_CHIP.get())) {
            Satellite sat = data.getSatFromFreq(ISatChip.getFreqS(slot(SLOT_CHIP)));
            if (sat != null && sat.tryRequestItems(world, x, y, z)) data.setDirty();
        }
    }

    /**
     * Original {@code InventoryUtil.tryAddItemToInventory(slots, 0, 14, stack)} for the landing capsule: fills matching
     * stacks first, then free slots; returns the remainder.
     */
    public ItemStack tryAddToInventory(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (int i = 0; i < 15 && !rest.isEmpty(); i++) {
            ItemStack s = slot(i);
            if (!s.isEmpty() && StackNbt.sameItemSameTags(s, rest) && s.getCount() < s.getMaxStackSize()) {
                int toAdd = Math.min(s.getMaxStackSize() - s.getCount(), rest.getCount());
                s.grow(toAdd);
                rest.shrink(toAdd);
            }
        }
        for (int i = 0; i < 15 && !rest.isEmpty(); i++) {
            if (slot(i).isEmpty()) {
                inventory.setStackInSlot(i, rest.copy());
                rest = ItemStack.EMPTY;
            }
        }
        setChanged();
        return rest;
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == SLOT_CHIP;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.satDock");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new com.hbm_m.inventory.menu.MachineSatDockMenu(id, inv, this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.getX() - 1, worldPosition.getY(), worldPosition.getZ() - 1,
                worldPosition.getX() + 2, worldPosition.getY() + 1, worldPosition.getZ() + 2);
    }

    /** Original {@code ISidedInventory}: slots {0-14}; nothing in (only chip slot 15 would be valid), everything out. */
    @Override
    protected com.hbm_m.blockentity.SidedItemAccess.Rules createSidedItemRules() {
        return new com.hbm_m.blockentity.SidedItemAccess.Rules() {
            @Override public int[] accessibleSlots(net.minecraft.core.Direction side) { return com.hbm_m.blockentity.SidedItemAccess.range(0, 14); }
            @Override public boolean canInsert(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return false; }
            @Override public boolean canExtract(int slot, net.minecraft.world.item.ItemStack stack, net.minecraft.core.Direction side) { return true; }
        };
    }
}

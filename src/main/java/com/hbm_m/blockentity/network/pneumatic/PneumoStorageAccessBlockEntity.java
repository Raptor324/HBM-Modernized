package com.hbm_m.blockentity.network.pneumatic;

import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.PneumoStorageAccessMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code TileEntityPneumoStorageAccess} (1.7.10): the access terminal.
 *
 * <p>It stores nothing itself. It only maintains a {@link com.hbm_m.api.pneumatic.StackCache
 * index} of everything within range in the pipe network and displays it as a single
 * searchable list - slots of the same kind from different storages appear as one
 * entry with the combined total.</p>
 *
 * <p>How much it sees is determined by the storages: each has its own pressure level and thus
 * its own range. A storage without compressed air is invisible to the terminal.</p>
 */
public class PneumoStorageAccessBlockEntity extends PneumaticMachineBlockEntity {

    public PneumoStorageAccessBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PNEUMO_STORAGE_ACCESS_BE.get(), pos, state, 0);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, PneumoStorageAccessBlockEntity be) {
        if (level.isClientSide()) return;
        be.tickNetwork(level, pos);
    }

    @Override
    protected boolean isItemValidForSlot(int slot, ItemStack stack) {
        return false;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.hbm_m.pneumatic_storage_access");
    }

    @Override
    public Component getDisplayName() {
        return getDefaultName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        return new PneumoStorageAccessMenu(id, inv, this);
    }
}

package com.hbm_m.blockentity.machines;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.inventory.menu.FluidTankMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Port of {@code TileEntityMachineOrbus} (1.7.10 Original) - a large fluid tank
 * ({@code TileEntityBarrel} subclass in the original, 512,000 mB). Identical logic to
 * {@link MachineFluidTankBlockEntity} (fill/drain, mode, explosion, MK2 network participation);
 * only the capacity and registration differ, same pattern as {@link Bat9000BlockEntity}.
 * <p>
 * <p>Like the original, it occupies five blocks in height and three by three in footprint
 * ({@code getDimensions {4,0,2,1,2,1}}). Ports are at the very bottom and very top - four
 * cells each, allowing an Orbus to be piped from both ends.
 */
public class OrbusBlockEntity extends MachineFluidTankBlockEntity {

    public static final int CAPACITY = 512_000;

    public OrbusBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ORBUS_BE.get(), pos, state, CAPACITY);
    }

    /** 1:1 TileEntityMachineOrbus: can store hot, highly corrosive, and antimatter fluids safely. */
    @Override
    protected boolean canStoreHighlyCorrosive() {
        return true;
    }

    @Override
    protected boolean canStoreAntimatter() {
        return true;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(ModBlocks.ORBUS.get().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluidTankMenu(id, inventory, this, this.data);
    }
}

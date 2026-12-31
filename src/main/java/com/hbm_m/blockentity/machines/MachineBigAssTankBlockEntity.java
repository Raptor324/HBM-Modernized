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
 * 1:1 port of {@code TileEntityMachineBigAssTank} (1.7.10): the large storage tank.
 *
 * <p>In the original simply a {@code TileEntityBarrel} with 16 million mB.</p>
 *
 * <p><b>Deviations:</b></p>
 * <ul>
 *   <li>The original throughput formulas ({@code max(50_000, freeVolume / 100)}) are
 *   <b>not</b> carried over. {@link MachineFluidTankBlockEntity} already scales throughput
 *   by fill level and additionally caps it at half of the contents per tick - without this
 *   cap, two equal-sized tanks could swap their entire contents every tick. The original
 *   formula lacks this guard; using it here would be a regression.</li>
 * </ul>
 *
 * <p>Antimatter blows up the tank as in the original - the inherited check from
 * {@link MachineFluidTankBlockEntity} already handles this without overriding.</p>
 */
public class MachineBigAssTankBlockEntity extends MachineFluidTankBlockEntity {

    /** Original: {@code super(16_000_000)}. */
    public static final int CAPACITY = 16_000_000;

    public MachineBigAssTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BIGASSTANK_BE.get(), pos, state, CAPACITY);
    }

    /** 1:1 TileEntityMachineBigAssTank: explodes only on antimatter; hot and highly corrosive fluids are safe. */
    @Override
    protected boolean canStoreHighlyCorrosive() {
        return true;
    }

    /** Original: {@code checkTilt(TiltType.UNAVOIDABLE, true)} - without a heavy foundation the tank always tilts. */
    @Override
    protected void updateTilt() {
        this.checkTilt(TiltType.UNAVOIDABLE, true);
    }

    @Override public int getFloorCount() { return 4 * 4; }
    @Override public BlockPos getFloorPosFromIndex(int index) { return this.standardFloor7x7(index); }
    @Override
    public Component getDisplayName() {
        return Component.translatable(ModBlocks.MACHINE_BIGASSTANK.get().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluidTankMenu(id, inventory, this, this.data);
    }
}

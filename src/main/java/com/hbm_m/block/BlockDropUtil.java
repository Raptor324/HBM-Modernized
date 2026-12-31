package com.hbm_m.block;

import com.hbm_m.platform.ModItemStackHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.Level;

/**
 * audit10: shared replacement for the original {@code breakBlock} loops ({@code dropContents(start, end)}):
 * slots [start, end) drop as items when the block is removed.
 */
public final class BlockDropUtil {

    private BlockDropUtil() {}

    public static void dropSlots(Level level, BlockPos pos, ModItemStackHandler inv, int start, int end) {
        if (level == null || level.isClientSide || inv == null) return;
        // Like BaseMachineBlockEntity#dropInventoryContents: do not spill when moved by Create/Sable (dupe)
        if (com.hbm_m.multiblock.ContraptionAssemblyGuard.isMoving()) return;
        int to = Math.min(end, inv.getSlots());
        SimpleContainer c = new SimpleContainer(Math.max(0, to - start));
        for (int i = start; i < to; i++) {
            c.setItem(i - start, inv.getStackInSlot(i).copy());
        }
        Containers.dropContents(level, pos, c);
    }
}

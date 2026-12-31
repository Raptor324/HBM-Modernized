package com.hbm_m.inventory.menu;

import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 1:1 {@code SlotPattern}: ghost filter slot - stores a copy (count 1), cannot be extracted. */
public class PatternSlot extends Slot {

    public PatternSlot(Container container, int index, int x, int y) {
        super(container, index, x, y);
    }

    @Override public boolean mayPickup(Player player) { return false; }
    @Override public int getMaxStackSize() { return 1; }

    @Override
    public void set(ItemStack stack) {
        if (!stack.isEmpty()) {
            stack = stack.copy();
            stack.setCount(1);
        }
        super.set(stack);
    }

    /**
     * Original {@code slotClick} of the filter containers: right-clicking an occupied filter cycles the mode,
     * otherwise the held item is set as a ghost (or cleared) and the pattern is reassigned.
     *
     * @return true if the click was handled here
     */
    public static boolean handle(AbstractContainerMenu menu, int slotId, int button, ClickType clickType, Player player,
                                 int start, int end, IntConsumer nextMode, BiConsumer<Integer, ItemStack> initPattern) {
        if (slotId < start || slotId > end) return false;

        Slot slot = menu.getSlot(slotId);
        ItemStack held = menu.getCarried();

        if (button == 1 && clickType == ClickType.PICKUP && slot.hasItem()) {
            if (!player.level().isClientSide) nextMode.accept(slotId);
        } else {
            slot.set(held);
            if (!player.level().isClientSide) initPattern.accept(slotId, slot.getItem());
        }
        return true;
    }
}

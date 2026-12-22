package com.hbm_m.blockentity;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.platform.LazyCap;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

/**
 * Original {@code ISidedInventory} ({@code getAccessibleSlotsFromSide} / {@code canInsertItem} / {@code canExtractItem}):
 * sided automation access. The GUI keeps operating on the full inventory; only hoppers/pipes see these rules.
 */
public final class SidedItemAccess {

    /** Original rules; {@code side} is the accessed block face. */
    public interface Rules {
        int[] accessibleSlots(Direction side);
        boolean canInsert(int slot, ItemStack stack, Direction side);
        boolean canExtract(int slot, ItemStack stack, Direction side);
    }

    private final Supplier<IItemHandlerModifiable> inventory;
    private final Rules rules;
    private final Map<Direction, LazyCap<IItemHandler>> cache = new EnumMap<>(Direction.class);

    public SidedItemAccess(Supplier<IItemHandlerModifiable> inventory, Rules rules) {
        this.inventory = inventory;
        this.rules = rules;
    }

    /** Returns the cached cross-loader {@link LazyCap} for {@code side}. */
    public LazyCap<IItemHandler> getCap(Direction side) {
        return cache.computeIfAbsent(side, d -> LazyCap.of(() -> new Handler(d)));
    }

    /** Returns the resolved {@link IItemHandler} for {@code side}, or {@code null} if invalidated. */
    public @Nullable IItemHandler getHandler(Direction side) {
        return getCap(side).orElse(null);
    }

    /** Fixed slot list independent of side (e.g. for an {@code IConditionalInvAccess} proxy cell). */
    public static IItemHandler fixed(Supplier<IItemHandlerModifiable> inventory, int[] slots,
                                     java.util.function.BiPredicate<Integer, ItemStack> canInsert,
                                     java.util.function.BiPredicate<Integer, ItemStack> canExtract) {
        SidedItemAccess access = new SidedItemAccess(inventory, new Rules() {
            @Override public int[] accessibleSlots(Direction side) { return slots; }
            @Override public boolean canInsert(int slot, ItemStack stack, Direction side) { return canInsert.test(slot, stack); }
            @Override public boolean canExtract(int slot, ItemStack stack, Direction side) { return canExtract.test(slot, stack); }
        });
        return access.new Handler(Direction.NORTH);
    }

    public void invalidate() {
        cache.values().forEach(LazyCap::invalidate);
        cache.clear();
    }

    /** Maps the exposed slots of a side onto 0..n-1. */
    private final class Handler implements IItemHandler {
        private final Direction side;

        Handler(Direction side) { this.side = side; }

        private int[] slots() { return rules.accessibleSlots(side); }

        private int real(int slot) {
            int[] s = slots();
            return slot >= 0 && slot < s.length ? s[slot] : -1;
        }

        @Override public int getSlots() { return slots().length; }

        @Override public @NotNull ItemStack getStackInSlot(int slot) {
            int r = real(slot);
            return r < 0 ? ItemStack.EMPTY : inventory.get().getStackInSlot(r);
        }

        @Override public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            int r = real(slot);
            if (r < 0 || stack.isEmpty() || !rules.canInsert(r, stack, side)) return stack;
            return inventory.get().insertItem(r, stack, simulate);
        }

        @Override public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            int r = real(slot);
            if (r < 0) return ItemStack.EMPTY;
            ItemStack present = inventory.get().getStackInSlot(r);
            if (present.isEmpty() || !rules.canExtract(r, present, side)) return ItemStack.EMPTY;
            return inventory.get().extractItem(r, amount, simulate);
        }

        @Override public int getSlotLimit(int slot) {
            int r = real(slot);
            return r < 0 ? 0 : inventory.get().getSlotLimit(r);
        }

        @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            int r = real(slot);
            return r >= 0 && rules.canInsert(r, stack, side);
        }
    }

    /** Original {@code IBatteryItem.getCharge}: battery charge, or -1 if not a battery. */
    public static long charge(ItemStack stack) {
        var hbm = com.hbm_m.api.energy.ItemEnergyAccess.getHbmProvider(stack);
        if (hbm.isPresent()) return hbm.get().getEnergyStored();
        var fe = com.hbm_m.api.energy.ItemEnergyAccess.getForgeEnergy(stack);
        if (fe.isPresent()) return fe.get().getEnergyStored();
        return -1;
    }

    /** Original {@code IBatteryItem.getMaxCharge}; -1 if not a battery. */
    public static long maxCharge(ItemStack stack) {
        var hbm = com.hbm_m.api.energy.ItemEnergyAccess.getHbmProvider(stack);
        if (hbm.isPresent()) return hbm.get().getMaxEnergyStored();
        var fe = com.hbm_m.api.energy.ItemEnergyAccess.getForgeEnergy(stack);
        if (fe.isPresent()) return fe.get().getMaxEnergyStored();
        return -1;
    }

    /** Empty battery (original consumer extract rule). */
    public static boolean isEmptyBattery(ItemStack stack) {
        return charge(stack) == 0;
    }

    /** Full battery (original producer extract rule). */
    public static boolean isFullBattery(ItemStack stack) {
        long c = charge(stack);
        return c >= 0 && c == maxCharge(stack);
    }

    /** Helper for {@code new int[] {a, ..., b}}. */
    public static int[] range(int fromInclusive, int toInclusive) {
        int[] r = new int[toInclusive - fromInclusive + 1];
        for (int i = 0; i < r.length; i++) r[i] = fromInclusive + i;
        return r;
    }
}

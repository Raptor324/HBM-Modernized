package com.hbm_m.api.pneumatic;

import java.util.Iterator;
import java.util.LinkedHashSet;

import com.hbm_m.api.pneumatic.StackCache.CacheSlot;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code SlotMonitor} (1.7.10): the monitor for a single storage slot.
 *
 * <p>Each storage provides one such monitor for each of its slots. Its sole job is to
 * detect changes and report them - whether a different item is now in it, the amount
 * increased or decreased, or the slot is no longer reachable from a terminal at all.</p>
 *
 * <p>This notification chain is why the storage network scales to many slots: terminals
 * never recalculate on their own; they receive the change notifications directly.</p>
 */
public class SlotMonitor {

    /** The slot this monitor watches. */
    public final int index;
    public final ISlotMonitorProvider parent;

    /** All aggregated slot caches that include this monitor. */
    public final LinkedHashSet<CacheSlot> viewedBy = new LinkedHashSet<>();

    @Nullable public Item item;
    public long stacksize;
    @Nullable public CompoundTag nbt;

    protected boolean hasAvailabilityChanged;
    protected boolean forceTypeUpdate;

    public SlotMonitor(int index, ISlotMonitorProvider parent) {
        this.index = index;
        this.parent = parent;
        this.hasAvailabilityChanged = true;
        this.forceTypeUpdate = true;
    }

    /** A snapshot of the contents without quantity - from this the cache builds its display stack. */
    @Nullable
    public ItemStack toZeroStack() {
        if (item == null) return null;
        ItemStack stack = new ItemStack(item, 0);
        if (nbt != null) com.hbm_m.platform.StackNbt.set(stack, nbt.copy());
        return stack;
    }

    /**
     * Original: {@code availabilityHasChanged}. The storage reports itself when its
     * availability has changed - e.g. because compressed air ran out or the pressure tier
     * was switched. Thus, range does not have to be recalculated every tick.
     */
    public void availabilityHasChanged() {
        this.hasAvailabilityChanged = true;
    }

    /** 1:1 port of {@code checkUpdate}: the actual check, once per tick. */
    public void checkUpdate() {

        PneumaticNet net = parent.getRelevantNetwork();

        if (hasAvailabilityChanged) {
            if (net != null) {
                for (StackCache cache : net.accessors) {
                    if (!cache.hasExpired && parent.isAvailableToCache(cache)) cache.addToCache(this);
                }
            }

            // Any endpoint that can no longer reach this slot loses it again.
            Iterator<CacheSlot> iterator = viewedBy.iterator();
            while (iterator.hasNext()) {
                CacheSlot slot = iterator.next();
                StackCache cache = slot.getStackCache();
                if (cache.hasExpired || !parent.isAvailableToCache(cache)) {
                    slot.removeMonitor(this);
                    iterator.remove();
                }
            }

            hasAvailabilityChanged = false;
        }

        ItemStack stack = parent.getSlotAt(index);
        long amount = parent.getAmountAt(index);

        boolean empty = stack == null || stack.isEmpty();
        boolean hasTypeChanged;

        if (empty || item == null) {
            hasTypeChanged = empty != (item == null);
        } else if (item != stack.getItem()) {
            hasTypeChanged = true;
        } else {
            CompoundTag tag = com.hbm_m.platform.StackNbt.read(stack);
            hasTypeChanged = (nbt == null) != (tag == null) || (nbt != null && !nbt.equals(tag));
        }

        if (hasTypeChanged || forceTypeUpdate) {

            // Unregister from all previous collection pools ...
            Iterator<CacheSlot> iterator = viewedBy.iterator();
            while (iterator.hasNext()) {
                iterator.next().removeMonitor(this);
                iterator.remove();
            }

            // ... adopt the new contents ...
            if (empty) {
                item = null;
                stacksize = 0;
                nbt = null;
            } else {
                item = stack.getItem();
                stacksize = amount;
                nbt = com.hbm_m.platform.StackNbt.copy(stack); // already a copy on 1.21.1, copied below for 1.20.1
                if (nbt != null) nbt = nbt.copy();
            }

            // ... and re-register.
            if (net != null) {
                for (StackCache cache : net.accessors) {
                    if (!cache.hasExpired && parent.isAvailableToCache(cache)) cache.addToCache(this);
                }
            }

            forceTypeUpdate = false;
            return;
        }

        if (stacksize != amount) {
            long delta = amount - stacksize;
            for (CacheSlot slot : viewedBy) slot.changeAmounts(delta);
            stacksize = amount;
        }
    }
}

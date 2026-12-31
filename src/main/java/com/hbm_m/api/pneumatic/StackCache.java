package com.hbm_m.api.pneumatic;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code StackCache} (1.7.10): the directory of an access point.
 *
 * <p>Each access point - a terminal, an input or output device - holds exactly one
 * cache. It lists which items it can reach in the network at all and how many of them.
 * Matching slots from different storages are merged into <b>one</b>
 * {@link CacheSlot}, whose stack size does not stop at 64.</p>
 *
 * <p>The cache does not recalculate anything itself. It is notified by the storages'
 * {@link SlotMonitor slot monitors} as soon as something changes there - keeping the overhead
 * small even with thousands of slots.</p>
 */
public class StackCache {

    public final BlockPos pos;
    public boolean hasExpired = false;

    /** Maps an item identity to its merged slot. */
    public final Map<Long, CacheSlot> cacheSlots = new LinkedHashMap<>();

    public StackCache(BlockPos pos) {
        this.pos = pos.immutable();
    }

    public void addToCache(SlotMonitor monitor) {
        long identity = getStackIdentity(monitor.item, monitor.nbt);
        CacheSlot cache = cacheSlots.computeIfAbsent(identity, k -> new CacheSlot(monitor.toZeroStack()));
        cache.addMonitor(monitor);
    }

    @Nullable
    public CacheSlot getSlotFromStack(ItemStack stack) {
        return cacheSlots.get(getStackIdentity(stack));
    }

    /**
     * Original: {@code consumeItemsAndReturnQuantity} - withdraw as many items as possible and
     * return how many were actually taken.
     */
    public long consumeItemsAndReturnQuantity(ItemStack stack, long amount) {
        long identity = getStackIdentity(stack);
        CacheSlot cache = cacheSlots.get(identity);
        if (cache == null) return 0L;

        long original = amount;

        for (SlotMonitor monitor : new LinkedHashSet<>(cache.monitors)) {
            ItemStack inSlot = monitor.parent.getSlotAt(monitor.index);
            if (getStackIdentity(inSlot) != identity) continue;

            amount = monitor.parent.useUpItem(monitor.index, amount);
            if (amount <= 0) break;
        }

        return original - amount;
    }

    /**
     * Original: {@code addItemsAndReturnQuantity} - first into slots of the same item, then into
     * empty slots that allow type assignment. Returns whatever did not fit.
     */
    public long addItemsAndReturnQuantity(ItemStack stack, long amount) {
        long identity = getStackIdentity(stack);
        CacheSlot cache = cacheSlots.get(identity);

        if (cache != null) {
            for (SlotMonitor monitor : new LinkedHashSet<>(cache.monitors)) {
                ItemStack inSlot = monitor.parent.getSlotAt(monitor.index);
                if (getStackIdentity(inSlot) != identity) continue;

                amount = monitor.parent.addItem(monitor.index, amount);
                if (amount <= 0) break;
            }
        }

        if (amount > 0) {
            CacheSlot emptySlots = cacheSlots.get(getNullIdentity());
            if (emptySlots != null) {
                for (SlotMonitor monitor : new LinkedHashSet<>(emptySlots.monitors)) {
                    if (!monitor.parent.allowTypeSetting()) continue;
                    if (!monitor.parent.getSlotAt(monitor.index).isEmpty()) continue;

                    amount = monitor.parent.setupType(monitor.index, stack, amount);
                    if (amount <= 0) break;
                }
            }
        }

        return amount;
    }

    public void dissolveCache() {
        for (CacheSlot slot : cacheSlots.values()) slot.destroy();
        cacheSlots.clear();
        hasExpired = true;
    }

    /**
     * 1:1 port of {@code CacheSlot}: multiple matching slots merged into one - a
     * slot with unlimited stack size pointing to the individual monitors.
     */
    public class CacheSlot {

        @Nullable public final ItemStack displayStack;
        public long stacksize;

        public final LinkedHashSet<SlotMonitor> monitors = new LinkedHashSet<>();

        public CacheSlot(@Nullable ItemStack stack) {
            if (stack != null && !stack.isEmpty()) {
                this.displayStack = stack.copy();
                this.displayStack.setCount(1);
                this.stacksize = stack.getCount();
            } else {
                this.displayStack = null;
                this.stacksize = 0;
            }
        }

        public void addMonitor(SlotMonitor monitor) {
            if (monitors.add(monitor)) {
                monitor.viewedBy.add(this);
                changeAmounts(monitor.stacksize);
            }
        }

        public void removeMonitor(SlotMonitor monitor) {
            if (monitors.remove(monitor)) {
                changeAmounts(-monitor.stacksize);
            }
        }

        public void destroy() {
            for (SlotMonitor monitor : monitors) monitor.viewedBy.remove(this);
            stacksize = 0;
        }

        public void changeAmounts(long delta) {
            stacksize += delta;
        }

        public StackCache getStackCache() {
            return StackCache.this;
        }
    }

    // ── Kennzahlen ──────────────────────────────────────────────────────────

    public static long getNullIdentity() {
        return 0L;
    }

    /**
     * Original: {@code getStackIdentity}. In 1.20 there is no metadata anymore, so only
     * the item and its NBT count.
     */
    public static long getStackIdentity(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return getNullIdentity();
        return getStackIdentity(stack.getItem(), com.hbm_m.platform.StackNbt.copy(stack));
    }

    public static long getStackIdentity(@Nullable Item item, @Nullable CompoundTag nbt) {
        if (item == null) return getNullIdentity();

        long identity = (long) BuiltInRegistries.ITEM.getId(item) * 27644437L;
        identity *= 27644437L;
        if (nbt != null) identity += nbt.hashCode();
        return identity;
    }
}

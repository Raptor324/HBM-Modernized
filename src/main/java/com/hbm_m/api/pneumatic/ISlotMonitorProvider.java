package com.hbm_m.api.pneumatic;

import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of {@code ISlotMonitorProvider} (1.7.10): what a storage must expose to the network.
 *
 * <p>Through this interface, {@link SlotMonitor slot monitors} and terminals interact with
 * the actual contents of a storage. Quantities use {@code long} because a mass storage
 * can hold more than an {@code ItemStack} can count.</p>
 */
public interface ISlotMonitorProvider {

    /** The monitors of this storage - ideally one per slot. */
    SlotMonitor[] getMonitors();

    /** The <b>actual</b> stack at this slot so the monitor sees changes. */
    ItemStack getSlotAt(int index);

    /** The amount at this slot. Mass storages count beyond the stack size limit. */
    long getAmountAt(int index);

    /** Extracts as much as possible and returns what could not be extracted. */
    long useUpItem(int index, long amount);

    /** Inserts as much as possible and returns what did not fit. */
    long addItem(int index, long amount);

    /** Populates an empty slot with a new item; returns the remainder. */
    long setupType(int index, ItemStack zeroStack, long amount);

    /** Whether new item types can be inserted via the terminal at all. */
    boolean allowTypeSetting();

    /** Whether this storage is reachable from the given access point. */
    boolean isAvailableToCache(StackCache cache);

    /** Monitors find all access points through the network. */
    @Nullable
    PneumaticNet getRelevantNetwork();

    /** Original: runs whenever a new terminal joins the network - it fetches all monitors. */
    default void onNewCacheHasJoined(StackCache stackCache) {
        for (SlotMonitor monitor : getMonitors()) {
            if (!stackCache.hasExpired && isAvailableToCache(stackCache)) {
                stackCache.addToCache(monitor);
            }
        }
    }

    default void updateMonitors() {
        for (SlotMonitor monitor : getMonitors()) monitor.checkUpdate();
    }
}

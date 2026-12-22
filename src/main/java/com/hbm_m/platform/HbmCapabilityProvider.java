package com.hbm_m.platform;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Cross-loader capability provider interface (Forge 1.20.1 + NeoForge 1.21.1/26.3).
 *
 * <p>Block entities override {@link #getHbmCapability(HbmCap, Direction)} and
 * {@link #invalidateHbmCaps()} once without {@code //? if forge} / {@code //? elif neoforge}
 * duplication. {@link com.hbm_m.blockentity.BaseHbmBlockEntity} bridges Forge's
 * {@code getCapability} / {@code invalidateCaps} to these methods, and
 * {@link com.hbm_m.capability.ModCapabilities#register} registers them on NeoForge.</p>
 */
public interface HbmCapabilityProvider {

    /** Cross-loader counterpart to Forge {@code getCapability(cap, side)}. */
    default <T> LazyCap<T> getHbmCapability(HbmCap<T> cap, @Nullable Direction side) {
        return HbmCaps.defaults((BlockEntity) this, cap, side);
    }

    /** Cross-loader counterpart to Forge {@code invalidateCaps()}; called on removal/invalidation. */
    default void invalidateHbmCaps() {
    }
}

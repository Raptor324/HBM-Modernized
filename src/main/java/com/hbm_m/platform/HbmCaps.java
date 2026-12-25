package com.hbm_m.platform;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.hbm_m.interfaces.IEnergyConnector;
import com.hbm_m.interfaces.IEnergyProvider;
import com.hbm_m.interfaces.IEnergyReceiver;

/**
 * Cross-loader capability helper (Forge 1.20.1 + NeoForge 1.21.1/26.3).
 */
public final class HbmCaps {

    private HbmCaps() {}

    /**
     * Queries a capability on any {@link BlockEntity} (HBM or third-party) across both loaders.
     */
    public static <T> LazyCap<T> get(@Nullable BlockEntity be, HbmCap<T> cap, @Nullable Direction side) {
        if (be == null || cap == null) return LazyCap.empty();
        //? if forge {
        return cap.forge != null ? LazyCap.fromForge(be.getCapability(cap.forge, side)) : LazyCap.empty();
        //?} elif neoforge {
        /*if (be instanceof HbmCapabilityProvider p) return p.getHbmCapability(cap, side);
        Level level = be.getLevel();
        if (level == null || cap.block == null) return LazyCap.empty();
        T v = level.getCapability(cap.block, be.getBlockPos(), be.getBlockState(), be, side);
        return LazyCap.ofObj(v);
        *///?}
    }

    /** Queries an item capability on an {@link ItemStack} across both loaders. */
    public static <T> LazyCap<T> item(@Nullable ItemStack stack, HbmCap<T> cap) {
        if (stack == null || stack.isEmpty() || cap == null) return LazyCap.empty();
        //? if forge {
        return cap.forge != null ? LazyCap.fromForge(stack.getCapability(cap.forge)) : LazyCap.empty();
        //?} elif neoforge {
        /*if (cap.item == null) return LazyCap.empty();
        return LazyCap.ofObj(stack.getCapability(cap.item));
        *///?}
    }

    /** Queries an item capability with an ignored side parameter. */
    public static <T> LazyCap<T> item(@Nullable ItemStack stack, HbmCap<T> cap, @Nullable Direction side) {
        return item(stack, cap);
    }

    /**
     * Unwraps a capability for NeoForge's {@code RegisterCapabilitiesEvent} without recursing
     * through {@code level.getCapability}.
     */
    public static <T> @Nullable T query(BlockEntity be, HbmCap<T> cap, @Nullable Direction side) {
        if (be instanceof HbmCapabilityProvider p) return p.getHbmCapability(cap, side).orElse(null);
        return resolveDefault(be, cap, side);
    }

    /**
     * Default capability resolution for block entities that do not override {@link HbmCapabilityProvider#getHbmCapability}.
     */
    public static <T> LazyCap<T> defaults(BlockEntity be, HbmCap<T> cap, @Nullable Direction side) {
        T v = resolveDefault(be, cap, side);
        return v != null ? LazyCap.ofObj(v) : LazyCap.empty();
    }

    @SuppressWarnings("unchecked")
    private static <T> @Nullable T resolveDefault(BlockEntity be, HbmCap<T> cap, @Nullable Direction side) {
        if (cap == HbmCap.HBM_ENERGY_PROVIDER) {
            if (be instanceof com.hbm_m.blockentity.BaseHbmBlockEntity hbm && !hbm.joinsEnergyNetwork()) return null;
            return be instanceof IEnergyProvider p && p.canConnectEnergy(side) ? (T) p : null;
        }
        if (cap == HbmCap.HBM_ENERGY_RECEIVER) {
            if (be instanceof com.hbm_m.blockentity.BaseHbmBlockEntity hbm && !hbm.joinsEnergyNetwork()) return null;
            return be instanceof IEnergyReceiver r && r.canConnectEnergy(side) ? (T) r : null;
        }
        if (cap == HbmCap.HBM_ENERGY_CONNECTOR) {
            return be instanceof IEnergyConnector c && c.canConnectEnergy(side) ? (T) c : null;
        }
        if (be instanceof com.hbm_m.blockentity.BaseHbmBlockEntity hbm) {
            if (cap == HbmCap.ITEM_HANDLER) return (T) hbm.getItemHandler(side);
            if (cap == HbmCap.FLUID_HANDLER) return (T) hbm.getFluidHandler(side);
            if (cap == HbmCap.ENERGY) {
                if (!hbm.joinsEnergyNetwork()) return null;
                return (T) hbm.getEnergyStorage(side);
            }
        }
        return null;
    }
}

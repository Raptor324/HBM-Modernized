package com.hbm_m.interfaces;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;

/**
 * Original {@code TileEntityProxyDyn.IProxyDelegateProvider} (fluid part): the core provides a
 * dedicated fluid participant for a specific port cell (e.g. only the chemical plant's cooling tanks).
 * The port cells ({@code UniversalMachinePartBlockEntity}) query using their own position;
 * {@code null} means: the core itself.
 */
public interface IFluidPartDelegateProvider {

    /** An {@code IFluidUserMK2} (sender/receiver) for this cell or {@code null}. */
    @Nullable
    Object getFluidDelegateForPart(BlockPos partPos);
}

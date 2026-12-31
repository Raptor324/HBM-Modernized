package com.hbm_m.interfaces;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Original {@code IConditionalInvAccess}: machines whose inventory access depends on the addressed port cell.
 * The port cells ({@code UniversalMachinePartBlockEntity}) query the core with their own position.
 */
public interface IConditionalInvAccess {

    //? if forge {
    /** Item handler for this exact cell and side; {@code null} means no access. */
    @Nullable
    net.minecraftforge.items.IItemHandler getConditionalItemHandler(BlockPos part, @Nullable Direction side);
    //?} elif neoforge {
    /*/^* Item-Handler fuer genau diese Zelle und Seite; {@code null} heisst: kein Zugriff. ^/
    @Nullable
    net.minecraftforge.items.IItemHandler getConditionalItemHandler(BlockPos part, @Nullable Direction side);
    *///?}
}

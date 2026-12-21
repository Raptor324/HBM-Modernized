package com.hbm_m.interfaces;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;


/**
 * Crosshair HUD when looking at a block
 */
public interface ILookOverlay {

    void printHook(LookOverlaySink sink, Level level, BlockPos pos);

    static void printGeneric(LookOverlaySink sink, Component title, int titleCol, int bgCol, List<Component> text) {
        sink.printGeneric(title, titleCol, bgCol, text);
    }
}

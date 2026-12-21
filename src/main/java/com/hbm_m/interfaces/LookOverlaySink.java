package com.hbm_m.interfaces;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/**
 * Server-safe abstraction for {@link ILookOverlay} crosshair HUD rendering.
 * Keeps {@code net.minecraft.client.*} types out of common block and item signatures.
 */
public interface LookOverlaySink {

    Player player();

    BlockPos aimedPos();

    boolean isHudVisible();

    void printGeneric(Component title, int titleCol, int bgCol, List<Component> text);

    void drawString(String text, int dx, int dy, int color, boolean shadow);

    void drawString(Component text, int dx, int dy, int color, boolean shadow);
}

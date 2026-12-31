package com.hbm_m.platform.legacy;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelHeightAccessor;

/**
 * [26.x] Renamed or semantically changed vanilla methods where simple renaming is not sufficient.
 * Invoked via Stonecutter rules {@code mc26_maxbuildheight} / {@code mc26_displayclientmessage}.
 */
public final class LevelCompat {

    private LevelCompat() {}

    /** Alt: {@code getMaxBuildHeight()} (exklusiv). Neu: {@code getMaxY()} (inklusiv). */
    public static int getMaxBuildHeight(LevelHeightAccessor level) {
        return level.getMaxY() + 1;
    }

    /** Alt: {@code player.displayClientMessage(msg, actionBar)}. */
    public static void displayClientMessage(Player player, Component message, boolean actionBar) {
        if (actionBar) {
            player.sendOverlayMessage(message);
        } else {
            player.sendSystemMessage(message);
        }
    }

	/**
	 * {@code level.getSkyDarken(partialTick)} from 1.21.1 (brightness factor ~0.2 night … 1.0 day). 26.x only provides
	 * the integer darkening level (0 … 11); converted like the old {@code 1 - darken/15}. Rule {@code mc26_misc6}.
	 */
	public static float skyDarken(net.minecraft.world.level.Level level, float partialTick) {
		return 1.0F - level.getSkyDarken() / 15.0F;
	}

	/**
	 * {@code Level#getTimeOfDay(partialTick)} from 1.21.1 (celestial angle 0..1, 0 = noon). In 26.x, the sun angle
	 * is an environment attribute in degrees ({@code SUN_ANGLE}); converted back to 0..1 here. The partial tick is omitted.
	 * The attribute requires a position; callers do not have one, so the world origin is used.
	 * Rule {@code mc26_time_of_day}.
	 */
	public static float getTimeOfDay(net.minecraft.world.level.Level level, float partialTick) {
		float degrees = level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.SUN_ANGLE, net.minecraft.world.phys.Vec3.ZERO);
		float t = degrees / 360.0F;
		return t - (float) Math.floor(t);
	}
}

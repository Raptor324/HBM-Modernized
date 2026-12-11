package com.hbm_m.platform.legacy;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelHeightAccessor;

/**
 * [26.x] Umbenannte oder semantisch geänderte Vanilla-Methoden, für die eine reine Umbenennung nicht reicht.
 * Aufgerufen über die Stonecutter-Regeln {@code mc26_maxbuildheight} / {@code mc26_displayclientmessage}.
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
	 * {@code level.getSkyDarken(partialTick)} aus 1.21.1 (Helligkeitsfaktor ~0.2 Nacht … 1.0 Tag). 26.x liefert nur noch
	 * den ganzzahligen Verdunklungsgrad (0 … 11); umgerechnet wie das alte {@code 1 - darken/15}. Regel {@code mc26_misc6}.
	 */
	public static float skyDarken(net.minecraft.world.level.Level level, float partialTick) {
		return 1.0F - level.getSkyDarken() / 15.0F;
	}

	/**
	 * {@code Level#getTimeOfDay(partialTick)} aus 1.21.1 (Himmelswinkel 0..1, 0 = Mittag). In 26.x ist der Sonnenwinkel
	 * ein Umgebungsattribut in Grad ({@code SUN_ANGLE}); hier auf 0..1 zurückgerechnet. Der Teil-Tick entfällt.
	 * Das Attribut verlangt eine Position; die Aufrufer kennen keine, daher der Weltursprung.
	 * Regel {@code mc26_time_of_day}.
	 */
	public static float getTimeOfDay(net.minecraft.world.level.Level level, float partialTick) {
<<<<<<< HEAD
		float degrees = level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.SUN_ANGLE, net.minecraft.world.phys.Vec3.ZERO);
=======
		float degrees = level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.SUN_ANGLE, net.minecraft.core.BlockPos.ZERO);
>>>>>>> 34fcae5204e621e2f66b02a294ca5e8c67510fa8
		float t = degrees / 360.0F;
		return t - (float) Math.floor(t);
	}
}

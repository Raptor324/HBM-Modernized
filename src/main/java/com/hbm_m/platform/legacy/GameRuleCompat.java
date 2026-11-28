package com.hbm_m.platform.legacy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * [26.x] {@code level.getGameRules().getBoolean(rule)} aus 1.21.1: In 26.x hat nur noch das {@link ServerLevel}
 * Spielregeln, und die Regeln sind {@link GameRule}-Objekte. Client-Welten bekommen den Standardwert.
 * Regel {@code mc26_game_rules}.
 */
public final class GameRuleCompat {

	/**
	 * Platzhalter für das entfernte {@code doFireTick}: 26.x steuert die Feuerausbreitung über
	 * {@code fireSpreadRadiusAroundPlayer} (0 = aus).
	 */
	public static final GameRule<Boolean> DO_FIRE_TICK = null;

	private GameRuleCompat() {}

	public static boolean getBoolean(Level level, GameRule<Boolean> rule) {
		if (rule == DO_FIRE_TICK) {
			return level instanceof ServerLevel server
					? server.getGameRules().get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER) != 0
					: true;
		}
		return level instanceof ServerLevel server ? server.getGameRules().get(rule) : rule.defaultValue();
	}
}

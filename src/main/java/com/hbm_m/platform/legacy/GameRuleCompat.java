package com.hbm_m.platform.legacy;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.GameRules;

/**
 * [26.x] {@code level.getGameRules().getBoolean(rule)} from 1.21.1: in 26.x, only {@link ServerLevel} has
 * game rules, and rules are {@link GameRule} objects. Client levels receive the default value.
 * Rule {@code mc26_game_rules}.
 */
public final class GameRuleCompat {

	/**
	 * Placeholder for the removed {@code doFireTick}: 26.x controls fire spread via
	 * {@code fireSpreadRadiusAroundPlayer} (0 = off).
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

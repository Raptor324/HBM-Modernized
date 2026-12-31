package com.hbm_m.platform.legacy;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.Permissions;

/**
 * [26.x] Replacement for {@code CommandSourceStack#hasPermission(int)}: in 26.x, instead of numeric levels there is a
 * {@code PermissionSet} with {@link Permission} objects. Rule {@code mc26_has_permission}.
 */
public final class PermissionCompat {

	private PermissionCompat() {}

	public static boolean has(CommandSourceStack source, int level) {
		Permission permission = switch (level) {
			case 0 -> null;
			case 1 -> Permissions.COMMANDS_MODERATOR;
			case 2 -> Permissions.COMMANDS_GAMEMASTER;
			case 3 -> Permissions.COMMANDS_ADMIN;
			default -> Permissions.COMMANDS_OWNER;
		};
		return permission == null || source.permissions().hasPermission(permission);
	}

	/** {@code player.hasPermissions(level)} aus 1.21.1. */
	public static boolean has(net.minecraft.world.entity.player.Player player, int level) {
		Permission permission = switch (level) {
			case 0 -> null;
			case 1 -> Permissions.COMMANDS_MODERATOR;
			case 2 -> Permissions.COMMANDS_GAMEMASTER;
			case 3 -> Permissions.COMMANDS_ADMIN;
			default -> Permissions.COMMANDS_OWNER;
		};
		return permission == null || player.permissions().hasPermission(permission);
	}
}

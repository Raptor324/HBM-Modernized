package com.hbm_m.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.api.space.SpaceApi;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.handler.HTTPHandler;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import com.hbm_m.platform.PlatformHooks;

import dev.architectury.platform.Platform;

import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Клиентский MOTD при входе в мир (одиночная игра и мультиплеер).
 * Решение о показе принимает клиент через свой конфиг (client.json -> enableMOTD),
 * сервер эти сообщения не отправляет.
 */
public final class ClientMotdHandler {

	private static final int CURSEFORGE_ORANGE = 0xFF9900;
	private static final int BOOSTY_ORANGE = 0xF15F2C;
	/** Сообщения показываются один раз за подключение к миру (не на каждую смену измерения). */
	private static boolean shownThisSession = false;
	/** Результат удалённой проверки анонса NTM Space (пишет фоновый поток, читает клиент). */
	private static volatile SpaceAnnouncement spaceAnnouncement;

	private ClientMotdHandler() {
	}

	public static void register() {
		if (ModClothConfig.get().enableMOTD && !SpaceApi.isInstalled()) {
			fetchSpaceAnnouncementAsync();
		}
		dev.architectury.event.events.client.ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(player -> {
			if (shownThisSession) {
				return;
			}
			shownThisSession = true;
			if (!ModClothConfig.get().enableMOTD) {
				return;
			}
			showMotd(player, !isSupportShown());
		});
		dev.architectury.event.events.client.ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> shownThisSession = false);
	}

	private static void fetchSpaceAnnouncementAsync() {
		Thread fetcher = new Thread(() -> {
			try {
				URL url = URI.create(HTTPHandler.SPACE_ANNOUNCEMENT_URL).toURL();
				String body = HTTPHandler.readResponse(url);
				SpaceAnnouncement parsed = parseSpaceAnnouncement(body);
				if (parsed != null) {
					spaceAnnouncement = parsed;
				}
			} catch (Exception e) {
				MainRegistry.LOGGER.debug("Space addon announcement check skipped: {}", e.getMessage());
			}
		}, "HBM-Space-Announcement");
		fetcher.setDaemon(true);
		fetcher.start();
	}

	private static SpaceAnnouncement parseSpaceAnnouncement(String body) {
		JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
		if (!getBoolean(obj, "enabled", false)) {
			return null;
		}
		String id = getString(obj, "id");
		if (id.isEmpty()) {
			return null;
		}
		String minHbmVersion = getString(obj, "minHbmVersion");
		String currentHbmVersion = Platform.getMod(RefStrings.MODID).getVersion();
		if (!HTTPHandler.isVersionAtLeast(currentHbmVersion, minHbmVersion)) {
			return null;
		}
		String currentTarget = Platform.getMinecraftVersion() + ":" + HTTPHandler.modrinthLoader();
		if (!containsTarget(obj, currentTarget)) {
			return null;
		}
		String modrinthUrl = sanitizePlatformUrl(getString(obj, "modrinth"), "modrinth.com");
		String curseforgeUrl = sanitizePlatformUrl(getString(obj, "curseforge"), "curseforge.com");
		if (modrinthUrl.isEmpty() && curseforgeUrl.isEmpty()) {
			return null;
		}
		return new SpaceAnnouncement(id, modrinthUrl, curseforgeUrl);
	}

	private static boolean getBoolean(JsonObject obj, String key, boolean fallback) {
		JsonElement element = obj.get(key);
		return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
				? element.getAsBoolean()
				: fallback;
	}

	private static String getString(JsonObject obj, String key) {
		JsonElement element = obj.get(key);
		return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
				? element.getAsString().trim()
				: "";
	}

	private static boolean containsTarget(JsonObject obj, String currentTarget) {
		JsonElement element = obj.get("targets");
		if (element == null || !element.isJsonArray()) {
			return false;
		}
		JsonArray targets = element.getAsJsonArray();
		for (JsonElement entry : targets) {
			if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()
					&& currentTarget.equalsIgnoreCase(entry.getAsString().trim())) {
				return true;
			}
		}
		return false;
	}

	private static String sanitizePlatformUrl(String rawUrl, String expectedDomain) {
		if (rawUrl.isEmpty()) {
			return "";
		}
		try {
			URI uri = URI.create(rawUrl);
			String scheme = uri.getScheme();
			String host = uri.getHost();
			if (scheme == null || host == null || !"https".equalsIgnoreCase(scheme)) {
				return "";
			}
			String lowerHost = host.toLowerCase(Locale.ROOT);
			if (lowerHost.equals(expectedDomain) || lowerHost.endsWith("." + expectedDomain)) {
				return rawUrl;
			}
		} catch (IllegalArgumentException ignored) {
			return "";
		}
		return "";
	}

	/**
	 * Флаг «сообщение о поддержке уже показано» живёт в {@code config/hbm_m/support_shown.flag}
	 * и переживает перезапуски игры (аналог старого серверного NBT-флага).
	 */
	private static boolean isSupportShown() {
		try {
			return Files.exists(getFlagFile("support_shown.flag"));
		} catch (Exception e) {
			return false;
		}
	}

	private static void markSupportShown() {
		writeFlag("support_shown.flag", "1", "MOTD support flag");
	}

	private static boolean isSpaceAnnouncementShown(String id) {
		try {
			Path flag = getFlagFile("space_addon_shown.flag");
			if (!Files.exists(flag)) {
				return false;
			}
			return id.equals(Files.readString(flag, StandardCharsets.UTF_8).trim());
		} catch (Exception e) {
			return false;
		}
	}

	private static void markSpaceAnnouncementShown(String id) {
		writeFlag("space_addon_shown.flag", id, "Space addon announcement flag");
	}

	private static void writeFlag(String fileName, String value, String description) {
		try {
			Path flag = getFlagFile(fileName);
			Files.createDirectories(flag.getParent());
			Files.writeString(flag, value, StandardCharsets.UTF_8);
		} catch (Exception e) {
			MainRegistry.LOGGER.warn("Failed to persist {}", description, e);
		}
	}

	private static Path getFlagFile(String fileName) {
		return PlatformHooks.getConfigDir().resolve("hbm_m").resolve(fileName);
	}

	private static void showMotd(LocalPlayer player, boolean firstTime) {
		String modVersion = Platform.getMod(RefStrings.MODID).getVersion();
		String mcVersion = Platform.getMinecraftVersion();

		player.displayClientMessage(Component.translatable(
				"message.hbm_m.loaded",
				Component.translatable("message.hbm_m.modernized").withStyle(ChatFormatting.YELLOW),
				modVersion,
				mcVersion
		), false);

		if (firstTime) {
			sendSupportMessage(player);
			markSupportShown();
		}

		if (HTTPHandler.modrinthUpdate != null) {
			sendUpdateMessages(player);
		} else if (!firstTime && !SpaceApi.isInstalled()) {
			SpaceAnnouncement announcement = spaceAnnouncement;
			if (announcement != null && !isSpaceAnnouncementShown(announcement.id)) {
				sendSpaceAnnouncement(player, announcement);
				markSpaceAnnouncementShown(announcement.id);
			}
		}
	}

	private static void sendSpaceAnnouncement(LocalPlayer player, SpaceAnnouncement announcement) {
		MutableComponent line = Component.translatable("message.hbm_m.space_addon_pitch")
				.withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY));

		if (!announcement.modrinthUrl.isEmpty()) {
			line.append(Component.literal(" "))
					.append(Component.translatable("message.hbm_m.button_modrinth")
							.withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withUnderlined(true)
									.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, announcement.modrinthUrl))));
		}

		if (!announcement.curseforgeUrl.isEmpty()) {
			line.append(Component.literal(" "))
					.append(Component.translatable("message.hbm_m.button_curseforge")
							.withStyle(Style.EMPTY.withColor(CURSEFORGE_ORANGE).withUnderlined(true)
									.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, announcement.curseforgeUrl))));
		}

		player.displayClientMessage(line, false);
	}

	private record SpaceAnnouncement(String id, String modrinthUrl, String curseforgeUrl) {
	}

	private static void sendSupportMessage(LocalPlayer player) {
		MutableComponent line = Component.translatable("message.hbm_m.support_pitch")
				.withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY));

		line.append(Component.literal(" "))
				.append(Component.translatable("message.hbm_m.button_boosty")
						.withStyle(Style.EMPTY.withColor(BOOSTY_ORANGE).withUnderlined(true)
								.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, HTTPHandler.BOOSTY_URL))));

		line.append(Component.literal(" "))
				.append(Component.translatable("message.hbm_m.button_crypto")
						.withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY).withUnderlined(true)
								.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, HTTPHandler.SUPPORT_PAGE_URL))));

		player.displayClientMessage(line, false);
	}

	private static void sendUpdateMessages(LocalPlayer player) {
		HTTPHandler.VersionUpdate modrinth = HTTPHandler.modrinthUpdate;
		HTTPHandler.VersionUpdate curseforge = HTTPHandler.curseforgeUpdate;

		player.displayClientMessage(
				Component.translatable("message.hbm_m.new_version", modrinth.versionNumber)
						.withStyle(ChatFormatting.YELLOW),
				false
		);

		MutableComponent downloadLine = Component.translatable("message.hbm_m.download_now")
				.withStyle(ChatFormatting.YELLOW);

		downloadLine.append(Component.translatable("message.hbm_m.button_modrinth")
				.withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withUnderlined(true)
						.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, modrinth.downloadUrl))));

		if (curseforge != null) {
			downloadLine.append(Component.literal(" "))
					.append(Component.translatable("message.hbm_m.button_curseforge")
							.withStyle(Style.EMPTY.withColor(CURSEFORGE_ORANGE).withUnderlined(true)
									.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, curseforge.downloadUrl))));
		}

		player.displayClientMessage(downloadLine, false);
	}
}

package com.hbm_m.platform.legacy.client;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

/**
 * [26.x] {@code new KeyMapping(name, …, String category)} aus 1.21.1: In 26.x ist die Kategorie ein
 * {@link KeyMapping.Category}-Objekt, das einmal registriert wird. Die alte Text-Kategorie (z. B.
 * {@code key.categories.hbm_m}) wird zu {@code hbm_m:<name>}. Regel {@code mc26_key_mapping}.
 */
public final class LegacyKeyMappings {

	private static final Map<String, KeyMapping.Category> CATEGORIES = new ConcurrentHashMap<>();

	private LegacyKeyMappings() {}

	public static KeyMapping.Category category(String legacy) {
		return CATEGORIES.computeIfAbsent(legacy, name -> {
			String path = name.toLowerCase(Locale.ROOT).replaceFirst("^key\\.categor(y|ies)\\.", "").replaceAll("[^a-z0-9_./-]", "_");
			return KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath("hbm_m", path.isEmpty() ? "general" : path));
		});
	}

	public static KeyMapping create(String name, int key, String category) {
		return new KeyMapping (name, key, category(category));
	}

	public static KeyMapping create(String name, InputConstants.Type type, int key, String category) {
		return new KeyMapping (name, type, key, category(category));
	}

	public static KeyMapping create(String name, IKeyConflictContext context, InputConstants.Type type, int key, String category) {
		return new KeyMapping (name, context, type, key, category(category));
	}

	public static KeyMapping create(String name, IKeyConflictContext context, KeyModifier modifier, InputConstants.Type type,
			int key, String category) {
		return new KeyMapping (name, context, modifier, type, key, category(category));
	}
}

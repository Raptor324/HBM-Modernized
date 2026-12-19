package com.hbm_m.platform.legacy.client;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.powerarmor.PowerArmorClientState;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * [26.x] Wärmebild im Modus {@code FULL_SHADER}, Ersatz für {@code powerarmor.overlay.HbmThermalHandler}
 * (Regel {@code mc26_thermal}).
 *
 * <p>Das Original zeichnete warme Entities selbst in einen eigenen Puffer und ließ danach eine PostChain laufen. Auf
 * 26.x gibt es dafür schon einen Puffer: Entities mit Umriss (Leuchten) landen gefüllt im Ziel
 * {@code minecraft:entity_outline}. Solange das Wärmebild an ist,
 * <ul>
 * <li>leuchten alle warmen Entities ({@code MinecraftThermalGlowMixin}),</li>
 * <li>ersetzt die PostChain {@code hbm_m:thermal} die Umriss-Kette von Vanilla ({@code LevelRendererThermalMixin}); sie
 * liest {@code minecraft:main} und die Silhouetten und schreibt das Wärmebild nach {@code minecraft:main}.</li>
 * </ul>
 * Wie im Original läuft der Effekt nur, wenn mindestens eine warme Entity im Bild ist. Abweichung: Silhouetten sind
 * auch hinter Wänden sichtbar, weil der Umriss-Puffer keine Tiefe hat.
 */
public final class HbmThermalHandler implements ResourceManagerReloadListener {

	public static final HbmThermalHandler INSTANCE = new HbmThermalHandler();

	/** PostChain unter {@code assets/hbm_m/post_effect/thermal.json}. */
	public static final ResourceLocation THERMAL_CHAIN = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "thermal");

	private HbmThermalHandler() {
	}

	@Override
	public void onResourceManagerReload(ResourceManager resourceManager) {
	}

	public static void cleanup() {
	}

	public static boolean isThermalShaderModeActive() {
		return PowerArmorClientState.isThermalActive()
				&& ModClothConfig.get().graphicEffects.thermalRenderMode == ModClothConfig.ThermalRenderMode.FULL_SHADER;
	}

	/** Wie {@code isHotEntity} im Original: alle Lebewesen, der eigene Spieler nur in der Außenansicht. */
	public static boolean isHotEntity(Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) return false;
		return entity instanceof LivingEntity;
	}
}

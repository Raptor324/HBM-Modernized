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
 * [26.x] Thermal vision in {@code FULL_SHADER} mode, replacing {@code powerarmor.overlay.HbmThermalHandler}
 * (rule {@code mc26_thermal}).
 *
 * <p>The original rendered warm entities into its own buffer and ran a PostChain afterward. In 26.x,
 * a buffer for this already exists: outlined (glowing) entities are written filled into the
 * {@code minecraft:entity_outline} target. While thermal vision is active:
 * <ul>
 * <li>all warm entities glow ({@code MinecraftThermalGlowMixin}),</li>
 * <li>the {@code hbm_m:thermal} PostChain replaces vanilla's outline chain ({@code LevelRendererThermalMixin}); it
 * reads {@code minecraft:main} and the silhouettes and writes the thermal image to {@code minecraft:main}.</li>
 * </ul>
 * As in the original, the effect runs only when at least one warm entity is in view. Difference: silhouettes are
 * also visible behind walls because the outline buffer has no depth.
 */
public final class HbmThermalHandler implements ResourceManagerReloadListener {

	public static final HbmThermalHandler INSTANCE = new HbmThermalHandler();

	/** PostChain at {@code assets/hbm_m/post_effect/thermal.json}. */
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

	/** Like {@code isHotEntity} in the original: all living entities, and the local player only in third-person view. */
	public static boolean isHotEntity(Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) return false;
		return entity instanceof LivingEntity;
	}
}

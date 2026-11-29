package com.hbm_m.platform.legacy.client;

import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * [26.x] Platzhalter für {@code powerarmor.overlay.HbmThermalHandler} (Wärmebild im Modus {@code FULL_SHADER}). Das
 * Original arbeitet mit der alten {@code PostChain}/{@code RenderTarget}-API (eigener Framebuffer, Entities per
 * {@code EntityRenderDispatcher#render} hineinzeichnen); in 26.x laufen Nachbearbeitung und Entity-Rendering über
 * Render-Graph und Render-States. Bis zur Neuumsetzung ist der Vollshader aus; die Rüstung selbst und der
 * Fallback-Modus sind nicht betroffen. Das Original ist für 26.x ausgeschlossen (build.neoforge.gradle.kts),
 * Regel {@code mc26_thermal} biegt den Import um.
 * TODO(26.x): Wärmebild als PostChain-Pipeline neu umsetzen.
 */
public final class HbmThermalHandler implements ResourceManagerReloadListener {

	public static final HbmThermalHandler INSTANCE = new HbmThermalHandler();

	private HbmThermalHandler() {
	}

	@Override
	public void onResourceManagerReload(ResourceManager resourceManager) {
	}

	public static void cleanup() {
	}

	public static boolean isThermalShaderModeActive() {
		return false;
	}
}

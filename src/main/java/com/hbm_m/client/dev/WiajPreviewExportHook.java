//? if forge {
package com.hbm_m.client.dev;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.wiaj.GuiWorldInAJar;
import com.hbm_m.wiaj.WiajLayoutVerifier;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.WiajScript;
import com.hbm_m.wiaj.action.ActionWait;
import com.hbm_m.wiaj.cannery.CanneryBase;
import com.hbm_m.wiaj.cannery.Jars;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.locale.Language;
import net.minecraft.world.Difficulty;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Dev-only WIAJ preview exporter ({@code -Dhbm.wiajExport=true}).
 * Auto-enters a superflat world, runs {@link WiajLayoutVerifier} on matching canneries,
 * renders every scene's keyframe beats to PNG via {@link TextureTarget}, writes {@code report.txt},
 * and exits cleanly.
 */
@Mod.EventBusSubscriber(modid = RefStrings.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class WiajPreviewExportHook {

	private static final Logger LOGGER = LogUtils.getLogger();
	private static final boolean ENABLED = Boolean.getBoolean("hbm.wiajExport")
			|| "true".equalsIgnoreCase(System.getenv("HBM_WIAJ_EXPORT"));

	private static int phase = 0; // 0=wait title, 1=world loading, 2=exporting, 3=done
	private static int titleTicks = 0;
	private static int worldTicks = 0;

	private WiajPreviewExportHook() { }

	@SubscribeEvent
	public static void onRenderTick(TickEvent.RenderTickEvent event) {
		if (!ENABLED || event.phase != TickEvent.Phase.END || phase == 3) return;
		Minecraft mc = Minecraft.getInstance();
		if (phase == 0) {
			if (mc.screen instanceof TitleScreen) {
				titleTicks++;
				if (titleTicks >= 10) {
					phase = 1;
					startSuperflatWorld(mc);
				}
			}
			return;
		}
		if (phase == 1) {
			if (mc.level != null && mc.player != null) {
				worldTicks++;
				if (worldTicks >= 20) {
					phase = 2;
					runExport(mc);
					phase = 3;
					mc.tell(mc::stop);
				}
			}
		}
	}

	private static void startSuperflatWorld(Minecraft mc) {
		String name = "wiaj_export_world";
		LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL,
				true, new GameRules(), WorldDataConfiguration.DEFAULT);
		HolderLookup.Provider registries = VanillaRegistries.createLookup();
		WorldOptions options = new WorldOptions(0L, false, false);
		mc.createWorldOpenFlows().createFreshLevel(name, settings, options,
				reg -> reg.lookupOrThrow(Registries.WORLD_PRESET)
						.getOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
	}

	private static void runExport(Minecraft mc) {
		int pxW = Integer.getInteger("hbm.wiajExportWidth", 1280);
		int pxH = Integer.getInteger("hbm.wiajExportHeight", 720);
		int scale = Integer.getInteger("hbm.wiajExportScale", 2);
		int guiW = pxW / scale;
		int guiH = pxH / scale;
		String filter = System.getProperty("hbm.wiajExportFilter", ".*");
		Pattern pattern = Pattern.compile(filter);
		String dirProp = System.getProperty("hbm.wiajExportDir", "wiaj_export");
		Path outDir = Paths.get(dirProp).isAbsolute() ? Paths.get(dirProp) : mc.gameDirectory.toPath().resolve(dirProp);

		try {
			Files.createDirectories(outDir);
		} catch (IOException e) {
			LOGGER.error("[WIAJ-EXPORT] Failed to create output dir {}", outDir, e);
			return;
		}

		Map<Class<?>, CanneryBase> jars = new LinkedHashMap<>();
		for (CanneryBase jar : Jars.canneries.values()) {
			jars.putIfAbsent(jar.getClass(), jar);
		}

		TextureTarget target = new TextureTarget(pxW, pxH, true, Minecraft.ON_OSX);
		List<String> report = new ArrayList<>();
		int totalErrors = 0;

		for (CanneryBase jar : jars.values()) {
			String simpleName = jar.getClass().getSimpleName();
			if (!pattern.matcher(simpleName).find()) continue;

			WiajScript verifyScript = jar.createScript();
			List<WiajLayoutVerifier.Violation> violations = WiajLayoutVerifier.verify(verifyScript, guiW, guiH, jar.seeAlso().length);
			long errors = violations.stream().filter(v -> v.severity() == WiajLayoutVerifier.Severity.ERROR).count();
			totalErrors += (int) errors;
			report.add(simpleName + ": " + errors + " errors, " + (violations.size() - errors) + " warnings");
			for (WiajLayoutVerifier.Violation v : violations) {
				report.add("  " + v);
			}

			Path jarDir = outDir.resolve(simpleName);
			try {
				Files.createDirectories(jarDir);
			} catch (IOException e) {
				LOGGER.error("[WIAJ-EXPORT] Failed to create {}", jarDir, e);
				continue;
			}

			WiajScript script = jar.createScript();
			GuiWorldInAJar screen = new GuiWorldInAJar(script,
					Language.getInstance().getOrDefault(jar.getName()), jar.getIcon(), jar.seeAlso());
			screen.init(mc, guiW, guiH);
			script.reset();
			script.freeRun = true;

			for (int s = 0; s < script.scenes.size(); s++) {
				int beat = 0;
				while (script.sceneNumber == s && script.currentScene != null) {
					WiajScene cur = script.currentScene;
					boolean isWaitBeat = cur.currentAction instanceof ActionWait w && w.getDuration() >= 30;
					if (isWaitBeat) {
						int settle = Math.min(15, ((ActionWait) cur.currentAction).getDuration() / 2);
						for (int t = 0; t < settle && script.sceneNumber == s; t++) {
							script.run();
						}
						script.interp = 1.0F;
						script.pause();
						String fileName = String.format("scene_%02d_beat_%d.png", s, beat++);
						renderToPng(mc, target, screen, guiW, guiH, jarDir.resolve(fileName));
						script.unpause();
					}
					script.run();
				}
			}
			script.freeRun = false;
		}

		target.destroyBuffers();
		report.add("TOTAL ERRORS: " + totalErrors);
		try {
			Files.write(outDir.resolve("report.txt"), report, StandardCharsets.UTF_8);
			LOGGER.info("[WIAJ-EXPORT] Done. {} total errors. Report: {}", totalErrors, outDir.resolve("report.txt"));
		} catch (IOException e) {
			LOGGER.error("[WIAJ-EXPORT] Failed to write report.txt", e);
		}
	}

	private static void renderToPng(Minecraft mc, TextureTarget target, GuiWorldInAJar screen,
			int guiW, int guiH, Path outFile) {
		target.clear(Minecraft.ON_OSX);
		target.bindWrite(true);

		Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
		VertexSorting prevSort = VertexSorting.DISTANCE_TO_ORIGIN;
		Matrix4f ortho = new Matrix4f().setOrtho(0.0F, guiW, guiH, 0.0F, 1000.0F, 21000.0F);
		RenderSystem.setProjectionMatrix(ortho, VertexSorting.ORTHOGRAPHIC_Z);

		GuiGraphics gui = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
		screen.render(gui, -1, -1, 0.0F);
		gui.flush();

		RenderSystem.setProjectionMatrix(prevProj, prevSort);
		target.unbindWrite();

		try (NativeImage img = new NativeImage(target.width, target.height, false)) {
			RenderSystem.bindTexture(target.getColorTextureId());
			img.downloadTexture(0, false);
			img.flipY();
			img.writeToFile(outFile);
		} catch (IOException e) {
			LOGGER.error("[WIAJ-EXPORT] Failed to write {}", outFile, e);
		}
	}
}
//?}

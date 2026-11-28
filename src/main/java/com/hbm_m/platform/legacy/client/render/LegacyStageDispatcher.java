package com.hbm_m.platform.legacy.client.render;

import java.lang.annotation.ElementType;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueBlocks;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterSky;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterTranslucentBlocks;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterTranslucentParticles;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterWeather;

/**
 * [26.x] Ruft die alten {@code RenderLevelStageEvent}-Handler ({@link LegacyStageListener}) aus den Stage-Events von
 * NeoForge 26 auf. Zuordnung der alten Stages:
 *
 * <ul>
 * <li>{@code AfterSky} → {@code AFTER_SKY}</li>
 * <li>{@code AfterOpaqueBlocks} → {@code AFTER_SOLID_BLOCKS}, {@code AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS}, {@code AFTER_CUTOUT_BLOCKS}</li>
 * <li>{@code AfterOpaqueFeatures} → {@code AFTER_ENTITIES}, {@code AFTER_BLOCK_ENTITIES}</li>
 * <li>{@code AfterTranslucentBlocks} → {@code AFTER_TRANSLUCENT_BLOCKS}, {@code AFTER_TRIPWIRE_BLOCKS}</li>
 * <li>{@code AfterTranslucentParticles} → {@code AFTER_PARTICLES}</li>
 * <li>{@code AfterWeather} → {@code AFTER_WEATHER}</li>
 * <li>{@code AfterLevel} → {@code AFTER_LEVEL}</li>
 * </ul>
 */
@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
public final class LegacyStageDispatcher {

	private static List<MethodHandle> handlers;

	private LegacyStageDispatcher() {}

	private static List<MethodHandle> handlers() {
		if (handlers == null) {
			List<MethodHandle> found = new ArrayList<>();
			var file = ModList.get().getModFileById(RefStrings.MODID);
			if (file != null) {
				file.getFile().getScanResult().getAnnotatedBy(LegacyStageListener.class, ElementType.METHOD).forEach(data -> {
					String methodName = data.memberName().substring(0, data.memberName().indexOf('('));
					try {
						Class<?> owner = Class.forName(data.clazz().getClassName(), true, LegacyStageDispatcher.class.getClassLoader());
						for (Method method : owner.getDeclaredMethods()) {
							if (method.getName().equals(methodName) && Modifier.isStatic(method.getModifiers())
									&& method.getParameterCount() == 1
									&& method.getParameterTypes()[0] == RenderLevelStageEvent.class) {
								method.setAccessible(true);
								found.add(MethodHandles.lookup().unreflect(method));
							}
						}
					} catch (ReflectiveOperationException | LinkageError e) {
						MainRegistry.LOGGER.error("[HBM-M] Stage-Listener {} nicht ladbar", data.memberName(), e);
					}
				});
			}
			handlers = found;
		}
		return handlers;
	}

	private static void dispatch(net.neoforged.neoforge.client.event.RenderLevelStageEvent event, RenderLevelStageEvent.Stage... stages) {
		for (RenderLevelStageEvent.Stage stage : stages) {
			RenderLevelStageEvent legacy = new RenderLevelStageEvent(event, stage);
			for (MethodHandle handler : handlers()) {
				try {
					handler.invoke(legacy);
				} catch (Throwable t) {
					MainRegistry.LOGGER.error("[HBM-M] Stage-Listener für {} fehlgeschlagen", stage, t);
				}
			}
		}
	}

	@SubscribeEvent
	public static void afterSky(AfterSky event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_SKY);
	}

	@SubscribeEvent
	public static void afterOpaqueBlocks(AfterOpaqueBlocks event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS, RenderLevelStageEvent.Stage.AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS,
				RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS);
	}

	@SubscribeEvent
	public static void afterOpaqueFeatures(AfterOpaqueFeatures event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_ENTITIES, RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES);
	}

	@SubscribeEvent
	public static void afterTranslucentBlocks(AfterTranslucentBlocks event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS, RenderLevelStageEvent.Stage.AFTER_TRIPWIRE_BLOCKS);
	}

	@SubscribeEvent
	public static void afterParticles(AfterTranslucentParticles event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_PARTICLES);
	}

	@SubscribeEvent
	public static void afterWeather(AfterWeather event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_WEATHER);
	}

	@SubscribeEvent
	public static void afterLevel(AfterLevel event) {
		dispatch(event, RenderLevelStageEvent.Stage.AFTER_LEVEL);
	}
}

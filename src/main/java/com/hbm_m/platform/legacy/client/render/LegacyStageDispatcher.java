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
import com.hbm_m.platform.legacy.client.LegacyRenderSystem;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraftforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.minecraftforge.client.event.RenderLevelStageEvent.AfterSky;
import net.minecraftforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

/**
 * [26.x] Invokes the legacy {@code RenderLevelStageEvent} handlers ({@link LegacyStageListener}) from the NeoForge 26
 * stage events. Mapping of the legacy stages:
 *
 * <ul>
 * <li>{@code AfterSky} → {@code AFTER_SKY}</li>
 * <li>{@code SubmitCustomGeometryEvent} → all stages in between, in legacy order</li>
 * <li>{@code AfterLevel} → {@code AFTER_LEVEL}</li>
 * </ul>
 *
 * <p>The intermediate stage events are unsuitable: custom drawing is disallowed during their RenderPass, and with
 * Order-Independent Transparency (OIT) they are partially skipped altogether. During collection, the geometry from
 * legacy handlers lands in the current frame via {@link RecordingBufferSource#currentCollector()}.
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

	private static void dispatch(LevelRenderState renderState, PoseStack poseStack, RenderLevelStageEvent.Stage... stages) {
		var camera = renderState.cameraRenderState;
		LegacyRenderSystem.setLegacyMatrices(new org.joml.Matrix4f(camera.projectionMatrix),
				new org.joml.Matrix3f(camera.viewRotationMatrix).transpose());
		for (RenderLevelStageEvent.Stage stage : stages) {
			RenderLevelStageEvent legacy = new RenderLevelStageEvent(renderState, poseStack, stage);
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
		dispatch(event.getLevelRenderState(), event.getPoseStack() != null ? event.getPoseStack() : new PoseStack(), RenderLevelStageEvent.Stage.AFTER_SKY);
	}

	@SubscribeEvent
	public static void submitGeometry(SubmitCustomGeometryEvent event) {
		SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
		RecordingBufferSource.setCurrentCollector(event.getSubmitNodeCollector());
		try {
			for (RenderLevelStageEvent.Stage stage : RenderLevelStageEvent.Stage.values()) {
				if (stage != RenderLevelStageEvent.Stage.AFTER_SKY && stage != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
					dispatch(event.getLevelRenderState(), event.getPoseStack(), stage);
				}
			}
		} finally {
			RecordingBufferSource.setCurrentCollector(previous);
		}
	}

	@SubscribeEvent
	public static void afterLevel(AfterLevel event) {
		dispatch(event.getLevelRenderState(), event.getPoseStack(), RenderLevelStageEvent.Stage.AFTER_LEVEL);
	}

	/**
	 * Weapons draw the hand in view space (empty modelview). 26.x draws only after collection and then multiplies
	 * by its own modelview; its inverse cancels that out.
	 */
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void beforeHand(RenderHandEvent event) {
		RecordingBufferSource.setCurrentCollector(event.getSubmitNodeCollector());
		RecordingBufferSource.setFlushTransform(RenderSystem.getModelViewMatrixCopy().invert());
	}

	@SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
	public static void afterHand(RenderHandEvent event) {
		RecordingBufferSource.setCurrentCollector(null);
		RecordingBufferSource.setFlushTransform(null);
	}
}

package com.hbm_m.platform.legacy.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import org.joml.Matrix4f;

import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * [26.x] Räumliche Geometrie in der GUI (Raketen-, Waffen- und Maschinenvorschau). Sie wird in GUI-Koordinaten
 * aufgezeichnet und als bildschirmgroßes Bild-im-Bild abgegeben: bei {@code endBatch()}/{@code flush()}, spätestens am
 * Ende des Bildschirms. Nur auf dem Render-Thread.
 */
public final class GuiGeometry {

	private static final GuiBuffer BUFFER = new GuiBuffer();
	private static final List<BiConsumer<PoseStack, SubmitNodeCollector>> DEFERRED = new ArrayList<>();
	private static GuiGraphicsExtractor target;
	private static float alpha = 1.0F;

	private GuiGeometry() {}

	public static MultiBufferSource.BufferSource source(GuiGraphicsExtractor gui) {
		if (target != gui) {
			// Reste eines anderen Bildes
			BUFFER.clear();
			DEFERRED.clear();
			target = gui;
		}
		return BUFFER;
	}

	/** Ob gerade GUI-Geometrie gesammelt wird. */
	public static boolean active() {
		return target != null;
	}

	/** Deckkraft der nächsten Abgabe. */
	public static void setAlpha(float value) {
		alpha = value;
	}

	/** Stellt einen Auftrag zurück; die Pose (GUI-Koordinaten) wird festgehalten. */
	public static void defer(PoseStack pose, BiConsumer<PoseStack, SubmitNodeCollector> job) {
		Matrix4f matrix = new Matrix4f(pose.last().pose());
		DEFERRED.add((base, collector) -> {
			base.pushPose();
			base.mulPose ((org.joml.Matrix4fc) matrix);
			job.accept(base, collector);
			base.popPose();
		});
	}

	public static void flush() {
		GuiGraphicsExtractor gui = target;
		float opacity = alpha;
		target = null;
		alpha = 1.0F;
		if (gui == null || (BUFFER.isEmpty() && DEFERRED.isEmpty())) return;
		GuiBuffer geometry = new GuiBuffer();
		BUFFER.handOver(geometry);
		List<BiConsumer<PoseStack, SubmitNodeCollector>> jobs = List.copyOf(DEFERRED);
		DEFERRED.clear();
		gui.submitPictureInPictureRenderState(new State(gui.guiWidth(), gui.guiHeight(), gui.peekScissorStack(), opacity, geometry, jobs));
	}

	private static final class GuiBuffer extends MultiBufferSource.BufferSource {
		@Override
		protected void flushToCurrent() {
			GuiGeometry.flush();
		}
	}

	private record State(int x1, int y1, ScreenRectangle scissorArea, float opacity, GuiBuffer geometry,
			List<BiConsumer<PoseStack, SubmitNodeCollector>> jobs) implements PictureInPictureRenderState {

		@Override
		public int x0() {
			return 0;
		}

		@Override
		public int y0() {
			return 0;
		}

		@Override
		public float scale() {
			return 1.0F;
		}

		@Override
		public ScreenRectangle bounds() {
			return PictureInPictureRenderState.getBounds(0, 0, x1, y1, scissorArea);
		}
	}

	private static final class Renderer extends PictureInPictureRenderer<State> {

		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		@Override
		protected void renderToTexture(State state, PoseStack ignored, SubmitNodeCollector collector) {
			Minecraft mc = Minecraft.getInstance();
			mc.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);
			float scale = mc.getWindow().getGuiScale();
			Matrix4f toPixels = new Matrix4f().scaling(scale);
			PoseStack pose = new PoseStack();
			pose.mulPose ((org.joml.Matrix4fc) toPixels);
			for (BiConsumer<PoseStack, SubmitNodeCollector> job : state.jobs) job.accept(pose, collector);
			RecordingBufferSource.setFlushTransform(toPixels);
			try {
				state.geometry.flushTo(collector);
			} finally {
				RecordingBufferSource.setFlushTransform(null);
			}
		}

		@Override
		protected void blitTexture(State state, GuiRenderState gui) {
			if (state.opacity >= 1.0F) {
				super.blitTexture(state, gui);
				return;
			}
			// Textur hat vormultiplizierte Deckkraft: alle vier Kanäle abschwächen.
			int color = (int) (state.opacity * 255.0F) * 0x01010101;
			super.blitTexture(state, new GuiRenderState() {
				@Override
				public void addBlitToCurrentLayer(BlitRenderState b) {
					gui.addBlitToCurrentLayer(new BlitRenderState(b.pipeline(), b.textureSetup(), b.pose(), b.x0(), b.y0(), b.x1(), b.y1(),
							b.u0(), b.u1(), b.v0(), b.v1(), color, b.scissorArea(), b.bounds()));
				}
			});
		}

		@Override
		protected String getTextureLabel() {
			return "hbm_m gui geometry";
		}
	}

	@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
	public static final class Events {

		private Events() {}

		@SubscribeEvent
		public static void register(RegisterPictureInPictureRenderersEvent event) {
			event.register(State.class, Renderer::new);
		}

		@SubscribeEvent(priority = EventPriority.LOWEST)
		public static void onScreenEnd(ScreenEvent.Render.Post event) {
			flush();
		}
	}
}

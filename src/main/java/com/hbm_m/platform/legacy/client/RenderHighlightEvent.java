package com.hbm_m.platform.legacy.client;

import com.hbm_m.lib.RefStrings;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * [26.x] NeoForges {@code RenderHighlightEvent} (1.21.1). 26.x sammelt den Block-Umriss über
 * {@link ExtractBlockOutlineRenderStateEvent}; {@link Bridge} hängt dort einen eigenen Zeichner ein, der dieses Event
 * feuert. Abbrechen unterdrückt wie früher den Vanilla-Umriss. Regel {@code mc26_highlight_event}.
 */
public abstract class RenderHighlightEvent extends Event implements ICancellableEvent {

	private final BlockHitResult target;
	private final PoseStack poseStack;
	private final MultiBufferSource buffers;

	private RenderHighlightEvent(BlockHitResult target, PoseStack poseStack, MultiBufferSource buffers) {
		this.target = target;
		this.poseStack = poseStack;
		this.buffers = buffers;
	}

	public BlockHitResult getTarget() {
		return target;
	}

	public Camera getCamera() {
		return Minecraft.getInstance().gameRenderer.getMainCamera();
	}

	public DeltaTracker getDeltaTracker() {
		return Minecraft.getInstance().getDeltaTracker();
	}

	public PoseStack getPoseStack() {
		return poseStack;
	}

	public MultiBufferSource getMultiBufferSource() {
		return buffers;
	}

	public static final class Block extends RenderHighlightEvent {
		private Block(BlockHitResult target, PoseStack poseStack, MultiBufferSource buffers) {
			super(target, poseStack, buffers);
		}
	}

	@EventBusSubscriber(modid = RefStrings.MODID, value = Dist.CLIENT)
	public static final class Bridge {

		private Bridge() {}

		@SubscribeEvent
		public static void onExtractOutline(ExtractBlockOutlineRenderStateEvent event) {
			BlockHitResult target = event.getHitResult();
			event.addCustomRenderer((state, collector, poseStack, levelState) -> fire(target, collector, poseStack));
		}

		private static boolean fire(BlockHitResult target, SubmitNodeCollector collector, PoseStack poseStack) {
			RecordingBufferSource buffers = new MultiBufferSource.BufferSource();
			SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
			RecordingBufferSource.setCurrentCollector(collector);
			try {
				return NeoForge.EVENT_BUS.post(new Block(target, poseStack, buffers)).isCanceled();
			} finally {
				buffers.flushTo(collector);
				RecordingBufferSource.setCurrentCollector(previous);
			}
		}
	}
}

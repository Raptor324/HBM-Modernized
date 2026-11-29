package com.hbm_m.platform.legacy.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * [26.x] Platzhalter für NeoForges {@code RenderHighlightEvent} (1.21.1). 26.x ersetzt das Block-Outline durch
 * {@code ExtractBlockOutlineRenderStateEvent} (Render-State statt direktem Zeichnen). Diese Klasse ist ein echtes Event,
 * damit die {@code @SubscribeEvent}-Handler registriert werden können, wird aber nie gefeuert: eigene Block-Outlines
 * (Multiblock-Rahmen, Bohrer-Abbaubereich) fehlen in 26.x bis zur Neuumsetzung. Regel {@code mc26_highlight_event}.
 * TODO(26.x): über ExtractBlockOutlineRenderStateEvent bzw. Gizmos neu umsetzen.
 */
public abstract class RenderHighlightEvent extends Event implements ICancellableEvent {

	private RenderHighlightEvent() {
	}

	public abstract BlockHitResult getTarget();

	public abstract Camera getCamera();

	public abstract DeltaTracker getDeltaTracker();

	public abstract PoseStack getPoseStack();

	public abstract MultiBufferSource getMultiBufferSource();

	public static final class Block extends RenderHighlightEvent {
		private Block() {
		}

		@Override
		public BlockHitResult getTarget() {
			throw new UnsupportedOperationException();
		}

		@Override
		public Camera getCamera() {
			throw new UnsupportedOperationException();
		}

		@Override
		public DeltaTracker getDeltaTracker() {
			throw new UnsupportedOperationException();
		}

		@Override
		public PoseStack getPoseStack() {
			throw new UnsupportedOperationException();
		}

		@Override
		public MultiBufferSource getMultiBufferSource() {
			throw new UnsupportedOperationException();
		}
	}
}

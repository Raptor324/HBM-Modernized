package com.hbm_m.platform.legacy.client.render;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;

/**
 * [26.x] {@code RenderLevelStageEvent} mit der API aus 1.21.1 ({@link #getStage()}, {@link Stage}, Kamera, Matrizen).
 *
 * <p>In NeoForge 26 ist das Event abstrakt und hat eine Unterklasse pro Stage. Diese Klasse umhüllt das echte Event;
 * {@link LegacyStageDispatcher} ruft damit die alten Handler auf. Stonecutter biegt den Typ hierher um
 * (Regel {@code mc26_stage_event}).
 */
public class RenderLevelStageEvent {

	public enum Stage {
		AFTER_SKY,
		AFTER_SOLID_BLOCKS,
		AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS,
		AFTER_CUTOUT_BLOCKS,
		AFTER_ENTITIES,
		AFTER_BLOCK_ENTITIES,
		AFTER_TRANSLUCENT_BLOCKS,
		AFTER_TRIPWIRE_BLOCKS,
		AFTER_PARTICLES,
		AFTER_WEATHER,
		AFTER_LEVEL
	}

	private final net.neoforged.neoforge.client.event.RenderLevelStageEvent delegate;
	private final Stage stage;

	public RenderLevelStageEvent(net.neoforged.neoforge.client.event.RenderLevelStageEvent delegate, Stage stage) {
		this.delegate = delegate;
		this.stage = stage;
	}

	public net.neoforged.neoforge.client.event.RenderLevelStageEvent getDelegate() {
		return delegate;
	}

	public Stage getStage() {
		return stage;
	}

	public PoseStack getPoseStack() {
		return delegate.getPoseStack();
	}

	public Matrix4f getModelViewMatrix() {
		return new Matrix4f(delegate.getModelViewMatrix());
	}

	public Matrix4f getProjectionMatrix() {
		return new Matrix4f(delegate.getLevelRenderState().cameraRenderState.projectionMatrix);
	}

	public Frustum getFrustum() {
		return delegate.getLevelRenderState().cameraRenderState.cullFrustum;
	}

	public LevelRenderer getLevelRenderer() {
		return delegate.getLevelRenderer();
	}

	public Camera getCamera() {
		return Minecraft.getInstance().gameRenderer.getMainCamera();
	}

	public DeltaTracker getPartialTick() {
		return Minecraft.getInstance().getDeltaTracker();
	}

	public int getRenderTick() {
		return (int) delegate.getLevelRenderState().gameTime;
	}
}

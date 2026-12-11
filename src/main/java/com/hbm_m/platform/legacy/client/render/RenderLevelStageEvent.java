package com.hbm_m.platform.legacy.client.render;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.LevelRenderState;

/**
 * [26.x] {@code RenderLevelStageEvent} mit der API aus 1.21.1 ({@link #getStage()}, {@link Stage}, Kamera, Matrizen).
 *
 * <p>In NeoForge 26 ist das Event abstrakt und hat eine Unterklasse pro Stage. Diese Klasse trägt dessen Daten;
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

	private final LevelRenderState renderState;
	private final PoseStack poseStack;
	private final Stage stage;

	public RenderLevelStageEvent(LevelRenderState renderState, PoseStack poseStack, Stage stage) {
		this.renderState = renderState;
		this.poseStack = poseStack;
		this.stage = stage;
	}

	public Stage getStage() {
		return stage;
	}

	public PoseStack getPoseStack() {
		return poseStack;
	}

	public Matrix4f getModelViewMatrix() {
		return new Matrix4f(renderState.cameraRenderState.viewRotationMatrix);
	}

	public Matrix4f getProjectionMatrix() {
		return new Matrix4f(renderState.cameraRenderState.projectionMatrix);
	}

	public Frustum getFrustum() {
		return renderState.cameraRenderState.cullFrustum;
	}

	public LevelRenderer getLevelRenderer() {
		return Minecraft.getInstance().levelRenderer;
	}

	public Camera getCamera() {
		return Minecraft.getInstance().gameRenderer.getMainCamera();
	}

	public DeltaTracker getPartialTick() {
		return Minecraft.getInstance().getDeltaTracker();
	}

	public int getRenderTick() {
		return (int) renderState.gameTime;
	}
}

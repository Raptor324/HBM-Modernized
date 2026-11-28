package com.hbm_m.platform.legacy.client.render;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.hbm_m.platform.legacy.client.model.BakedModel;
import com.hbm_m.platform.legacy.client.model.LegacyBlockStateModels;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] {@code BlockRenderDispatcher} aus 1.21.1 ({@code Minecraft#getBlockRenderer()},
 * {@code EntityRendererProvider.Context#getBlockRenderDispatcher()}). {@link #renderSingleBlock} gibt das Blockmodell
 * über {@code SubmitNodeCollector#submitBlockModel} an den Collector des laufenden Legacy-Renderers.
 * Stonecutter ersetzt Typ und Zugriffe (Regel {@code mc26_block_renderer}).
 */
public final class BlockRenderDispatcher {

	public static final BlockRenderDispatcher INSTANCE = new BlockRenderDispatcher();

	private BlockRenderDispatcher() {}

	public BlockStateModel getBlockStateModel(BlockState state) {
		return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
	}

	/** Alte Form: das Blockmodell als {@link BakedModel}. */
	public BakedModel getBlockModel(BlockState state) {
		return LegacyBlockStateModels.toLegacy(getBlockStateModel(state));
	}

	public void renderSingleBlock(BlockState state, PoseStack poseStack, Object buffers, int light, int overlay) {
		SubmitNodeCollector collector = RecordingBufferSource.currentCollector();
		if (collector == null || state == null || state.isAir()) return;
		List<BlockStateModelPart> parts = new ArrayList<>();
		getBlockStateModel(state).collectParts(RandomSource.create(42L), parts);
		if (parts.isEmpty()) return;
		collector.submitBlockModel(poseStack, renderType(parts), parts, tints(state), light, overlay, 0);
	}

	/** NeoForge-Form mit {@code ModelData} und {@code RenderType}; beide werden in 26.x nicht gebraucht. */
	public void renderSingleBlock(BlockState state, PoseStack poseStack, Object buffers, int light, int overlay,
			Object modelData, Object renderType) {
		renderSingleBlock(state, poseStack, buffers, light, overlay);
	}

	private static RenderType renderType(List<BlockStateModelPart> parts) {
		for (BlockStateModelPart part : parts) {
			for (Direction d : Direction.values()) {
				for (BakedQuad q : part.getQuads(d)) {
					if ((q.materialInfo().flags() & BakedQuad.FLAG_TRANSLUCENT) != 0) return RenderTypes.translucentMovingBlock();
				}
			}
			for (BakedQuad q : part.getQuads(null)) {
				if ((q.materialInfo().flags() & BakedQuad.FLAG_TRANSLUCENT) != 0) return RenderTypes.translucentMovingBlock();
			}
		}
		return RenderTypes.cutoutMovingBlock();
	}

	private static int[] tints(BlockState state) {
		int[] out = new int[4];
		for (int i = 0; i < out.length; i++) {
			BlockTintSource source = Minecraft.getInstance().getBlockColors().getTintSource(state, i);
			out[i] = source != null ? source.color(state) : -1;
		}
		return out;
	}
}

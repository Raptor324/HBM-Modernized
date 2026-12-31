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
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] {@code BlockRenderDispatcher} from 1.21.1 ({@code Minecraft#getBlockRenderer()},
 * {@code EntityRendererProvider.Context#getBlockRenderDispatcher()}). {@link #renderSingleBlock} submits the block model
 * via {@code SubmitNodeCollector#submitBlockModel} to the active legacy renderer's collector.
 * Stonecutter replaces the type and accesses (rule {@code mc26_block_renderer}).
 */
public final class BlockRenderDispatcher {

	public static final BlockRenderDispatcher INSTANCE = new BlockRenderDispatcher();

	private BlockRenderDispatcher() {}

	public BlockStateModel getBlockStateModel(BlockState state) {
		return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
	}

	/** Legacy form: the block model as {@link BakedModel}. */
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

	/** NeoForge overload with {@code ModelData} and {@code RenderType}; neither is needed in 26.x. */
	public void renderSingleBlock(BlockState state, PoseStack poseStack, Object buffers, int light, int overlay,
			Object modelData, Object renderType) {
		renderSingleBlock(state, poseStack, buffers, light, overlay);
	}

	/**
	 * {@code renderLiquid(pos, level, consumer, state, fluidState)} (1.21.1): in 26.x fluids go through the
	 * section mesher with no public per-block call. No-op placeholder (WIAJ does not display fluids).
	 */
	public void renderLiquid(net.minecraft.core.BlockPos pos, net.minecraft.world.level.BlockAndTintGetter level,
			com.mojang.blaze3d.vertex.VertexConsumer consumer, BlockState state, net.minecraft.world.level.material.FluidState fluid) {
	}

	/** {@code getModelRenderer()} (1.21.1): only {@code tesselateWithAO}, see {@link ModelRenderer}. */
	public ModelRenderer getModelRenderer() {
		return ModelRenderer.INSTANCE;
	}

	/**
	 * Simplified {@code ModelBlockRenderer}: writes the block model's quads directly into the consumer
	 * (full brightness, tinting from block colors, no ambient occlusion, faces culled against neighbor blocks
	 * only when {@code checkSides} is true).
	 */
	public static final class ModelRenderer {
		static final ModelRenderer INSTANCE = new ModelRenderer();

		private ModelRenderer() {}

		public void tesselateWithAO(net.minecraft.world.level.BlockAndTintGetter level, Object model, BlockState state,
				net.minecraft.core.BlockPos pos, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer,
				boolean checkSides, RandomSource random, long seed, int overlay) {
			if (state == null || state.isAir()) return;
			List<BlockStateModelPart> parts = new ArrayList<>();
			random.setSeed(seed);
			INSTANCE_DISPATCHER().getBlockStateModel(state).collectParts(random, parts);
			int[] tints = tints(state);
			com.mojang.blaze3d.vertex.QuadInstance instance = new com.mojang.blaze3d.vertex.QuadInstance();
			instance.setLightCoords(LightTexture.FULL_BRIGHT);
			instance.setOverlayCoords(overlay);
			for (BlockStateModelPart part : parts) {
				for (Direction d : Direction.values()) {
					if (checkSides && !net.minecraft.world.level.block.Block.shouldRenderFace(state, level.getBlockState(pos.relative(d)), d)) continue;
					for (BakedQuad q : part.getQuads(d)) put(pose, consumer, q, tints, instance);
				}
				for (BakedQuad q : part.getQuads(null)) put(pose, consumer, q, tints, instance);
			}
		}

		/** {@code renderModel(pose, consumer, state, model, r, g, b, light, overlay)}: all quads, RGB applied only to tinted faces. */
		public void renderModel(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, BlockState state, Object model,
				float r, float g, float b, int light, int overlay) {
			if (state == null || state.isAir()) return;
			List<BlockStateModelPart> parts = new ArrayList<>();
			INSTANCE_DISPATCHER().getBlockStateModel(state).collectParts(RandomSource.create(42L), parts);
			com.mojang.blaze3d.vertex.QuadInstance instance = new com.mojang.blaze3d.vertex.QuadInstance();
			instance.setLightCoords(light);
			instance.setOverlayCoords(overlay);
			int tint = FastColor.ARGB32.colorFromFloat(1.0F, r, g, b);
			for (BlockStateModelPart part : parts) {
				for (Direction d : Direction.values()) {
					for (BakedQuad q : part.getQuads(d)) {
						instance.setColor(q.materialInfo().isTinted() ? tint : -1);
						consumer.putBakedQuad(pose, q, instance);
					}
				}
				for (BakedQuad q : part.getQuads(null)) {
					instance.setColor(q.materialInfo().isTinted() ? tint : -1);
					consumer.putBakedQuad(pose, q, instance);
				}
			}
		}

		private static void put(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer consumer, BakedQuad quad, int[] tints,
				com.mojang.blaze3d.vertex.QuadInstance instance) {
			int tint = quad.materialInfo().tintIndex();
			instance.setColor(tint >= 0 && tint < tints.length && tints[tint] != -1 ? (0xFF000000 | tints[tint]) : -1);
			consumer.putBakedQuad(pose.last(), quad, instance);
		}

		private static BlockRenderDispatcher INSTANCE_DISPATCHER() {
			return BlockRenderDispatcher.INSTANCE;
		}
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

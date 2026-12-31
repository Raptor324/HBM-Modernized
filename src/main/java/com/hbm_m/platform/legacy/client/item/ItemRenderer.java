package com.hbm_m.platform.legacy.client.item;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.hbm_m.platform.legacy.client.model.BakedModel;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * [26.x] {@code ItemRenderer} with the 1.21.1 API ({@code renderStatic}, {@code render}, {@code getModel}) for
 * BERs/entity renderers/BEWLRs that draw items in the world. In 26.x this runs through {@code ItemModelResolver} and
 * {@code ItemStackRenderState#submit}; the target is the {@code SubmitNodeCollector} of the running legacy renderer
 * ({@link RecordingBufferSource#currentCollector()}). Rules {@code mc26_item_renderer*}.
 *
 * <p>{@link #getModel} returns a neutral model without display transforms: in 26.x the item definition already applies
 * the transform, so BEWLRs that apply it again themselves get the identity.
 */
public final class ItemRenderer {

	public static final ItemRenderer INSTANCE = new ItemRenderer();

	private ItemRenderer() {}

	public void renderStatic(ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack poseStack,
			MultiBufferSource buffers, Level level, int seed) {
		submit(stack, context, null, light, overlay, poseStack, level, seed);
	}

	public void renderStatic(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand,
			PoseStack poseStack, MultiBufferSource buffers, Level level, int light, int overlay, int seed) {
		submit(stack, context, entity, light, overlay, poseStack, level, seed);
	}

	public void render(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poseStack,
			MultiBufferSource buffers, int light, int overlay, BakedModel model) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		// Vanilla draws the PASSED model (display transform + quads) - not the stack's model.
		// For BEWLR items, the latter is the special renderer of this very stack; it would re-enter here
		// (infinite recursion, e.g. GunB92ItemRenderer with its flat icon model).
		if (model != null && model != BakedModel.EMPTY && !model.isCustomRenderer()) {
			submitModel(stack, context, leftHand, light, overlay, poseStack, model);
			return;
		}
		// No 26.x-composable model (e.g. vanilla block model): draw its own item model as before
		// - but never from within the BEWLR of the same item.
		if (LegacyBewlrSpecialRenderer.renderingItem() == stack.getItem()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		submit(stack, context, null, light, overlay, poseStack, mc.level, 0);
	}

	public BakedModel getModel(ItemStack stack, Level level, LivingEntity entity, int seed) {
		return BakedModel.EMPTY;
	}

	/** The passed model for the stack: display transform of the context, then its quads. */
	private static void submitModel(ItemStack stack, ItemDisplayContext context, boolean leftHand, int light, int overlay,
			PoseStack poseStack, BakedModel model) {
		SubmitNodeCollector collector = RecordingBufferSource.currentCollector();
		boolean gui = collector == null && com.hbm_m.platform.legacy.client.GuiGeometry.active();
		if (collector == null && !gui) {
			return;
		}
		List<BakedQuad> quads = model.getQuads(null, null, RandomSource.create());
		if (quads.isEmpty()) {
			return;
		}
		ItemQuads itemQuads = ItemQuads.split(quads);
		int[] tints = tints(stack, quads);
		ItemTransform transform = model.getTransforms().getTransform(context);
		// ItemTransform#apply includes the centering (-0.5) that ItemRenderer#render used to do itself.
		BiConsumer<PoseStack, SubmitNodeCollector> job = (pose, target) -> {
			transform.apply(leftHand, pose);
			target.submitItem(pose, context, light, overlay, 0, tints, itemQuads, ItemStackRenderState.FoilType.NONE);
		};
		if (gui) {
			com.hbm_m.platform.legacy.client.GuiGeometry.defer(poseStack, job);
		} else {
			poseStack.pushPose();
			job.accept(poseStack, collector);
			poseStack.popPose();
		}
	}

	/** Color table by tint index (like ItemRenderer.renderQuadList in 1.21.1: getColor(stack, tintIndex)). */
	private static int[] tints(ItemStack stack, List<BakedQuad> quads) {
		int max = -1;
		for (BakedQuad quad : quads) {
			max = Math.max(max, quad.materialInfo().tintIndex());
		}
		if (max < 0) {
			return new int[0];
		}
		int[] tints = new int[max + 1];
		for (int i = 0; i <= max; i++) {
			tints[i] = ItemColors.color(stack, i);
		}
		return tints;
	}

	/**
	 * Stacks whose model is currently being resolved or drawn. A BEWLR that points back here for the same stack
	 * (such as a fallback icon) would otherwise end up back in its own BEWLR: StackOverflowError (B92 in inventory).
	 */
	private static final java.util.Set<ItemStack> ACTIVE = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

	private static void guarded(ItemStack stack, Runnable action) {
		if (!ACTIVE.add(stack)) return;
		try {
			action.run();
		} finally {
			ACTIVE.remove(stack);
		}
	}

	private static void submit(ItemStack stack, ItemDisplayContext context, LivingEntity owner, int light, int overlay,
			PoseStack poseStack, Level level, int seed) {
		if (stack != null && ACTIVE.contains(stack)) return;
		SubmitNodeCollector collector = RecordingBufferSource.currentCollector();
		boolean gui = collector == null && com.hbm_m.platform.legacy.client.GuiGeometry.active();
		if ((collector == null && !gui) || stack == null || stack.isEmpty()) {
			return;
		}
		ItemStackRenderState state = new ItemStackRenderState();
		guarded(stack, () -> Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, context, level, owner, seed));
		if (state.isEmpty()) return;
		if (gui) {
			com.hbm_m.platform.legacy.client.GuiGeometry.defer(poseStack, (pose, target) -> guarded(stack, () -> state.submit(pose, target, light, overlay, 0)));
		} else {
			guarded(stack, () -> state.submit(poseStack, collector, light, overlay, 0));
		}
	}
}

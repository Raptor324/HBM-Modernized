package com.hbm_m.platform.legacy.client.item;

import com.hbm_m.platform.legacy.client.MultiBufferSource;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.hbm_m.platform.legacy.client.model.BakedModel;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * [26.x] {@code ItemRenderer} mit der API aus 1.21.1 ({@code renderStatic}, {@code render}, {@code getModel}) für
 * BERs/Entity-Renderer/BEWLRs, die Items in der Welt zeichnen. In 26.x läuft das über {@code ItemModelResolver} und
 * {@code ItemStackRenderState#submit}; als Ziel dient der {@code SubmitNodeCollector} des laufenden Legacy-Renderers
 * ({@link RecordingBufferSource#currentCollector()}). Regeln {@code mc26_item_renderer*}.
 *
 * <p>{@link #getModel} liefert ein neutrales Modell ohne Display-Transformationen: Die Transformation wendet in 26.x
 * schon die Item-Definition an; die BEWLRs, die sie selbst noch einmal anwenden, bekommen so die Identität.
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
		Minecraft mc = Minecraft.getInstance();
		submit(stack, context, null, light, overlay, poseStack, mc.level, 0);
	}

	public BakedModel getModel(ItemStack stack, Level level, LivingEntity entity, int seed) {
		return BakedModel.EMPTY;
	}

	/**
	 * Stacks, deren Modell gerade aufgelöst oder gezeichnet wird. Ein BEWLR, der für denselben Stack wieder hierher
	 * zeigt (etwa ein Ersatz-Icon), landete sonst wieder im eigenen BEWLR: StackOverflowError (B92 im Inventar).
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

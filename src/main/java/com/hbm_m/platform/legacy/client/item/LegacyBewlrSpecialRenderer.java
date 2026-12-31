package com.hbm_m.platform.legacy.client.item;

import java.util.function.Consumer;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] {@code SpecialModelRenderer} that invokes the item's legacy BEWLR ({@link IClientItemExtensions#getCustomRenderer()}).
 * Item definitions use it as {@code {"type": "minecraft:special", "base": …, "model": {"type":
 * "hbm_m:legacy_bewlr"}}}. 26.x no longer passes {@link ItemDisplayContext} through to special renderers; it is
 * provided by {@link #currentContext()} (set by {@code SpecialModelWrapperContextMixin} during {@code update}).
 */
public final class LegacyBewlrSpecialRenderer implements SpecialModelRenderer<LegacyBewlrSpecialRenderer.Argument> {

	public static final LegacyBewlrSpecialRenderer INSTANCE = new LegacyBewlrSpecialRenderer();

	private static final ThreadLocal<ItemDisplayContext> CONTEXT = ThreadLocal.withInitial(() -> ItemDisplayContext.NONE);
	/** Item whose BEWLR is currently running on this thread; {@code null} outside a BEWLR call. */
	private static final ThreadLocal<Item> RENDERING = new ThreadLocal<>();
	private static boolean loggedFailure;
	private static boolean loggedRecursion;

	public record Argument(ItemStack stack, ItemDisplayContext context) {
	}

	public static void setCurrentContext(ItemDisplayContext context) {
		CONTEXT.set(context == null ? ItemDisplayContext.NONE : context);
	}

	public static ItemDisplayContext currentContext() {
		return CONTEXT.get();
	}

	/** Siehe {@link #RENDERING}. */
	public static @Nullable Item renderingItem() {
		return RENDERING.get();
	}

	@Override
	public Argument extractArgument(ItemStack stack) {
		return new Argument(stack.copy(), currentContext());
	}

	@Override
	public void submit(Argument argument, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay,
			boolean glint, int outlineColor) {
		if (argument == null || argument.stack().isEmpty()) {
			return;
		}
		// Same BEWLR again (e.g. ItemRenderer.render with its own stack): infinite recursion without abort.
		Item item = argument.stack().getItem();
		if (RENDERING.get() == item) {
			if (!loggedRecursion) {
				loggedRecursion = true;
				MainRegistry.LOGGER.error("[HBM-M] BEWLR für {} ruft sich selbst auf - abgebrochen", item, new IllegalStateException("BEWLR re-entered"));
			}
			return;
		}
		BlockEntityWithoutLevelRenderer renderer = LegacyItemRenderers.rendererFor(item);
		if (renderer == null) {
			return;
		}
		RecordingBufferSource buffers = new RecordingBufferSource();
		SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
		RecordingBufferSource.setCurrentCollector(collector);
		RENDERING.set(item);
		try {
			renderer.renderByItem(argument.stack(), argument.context(), poseStack, buffers, light, overlay);
		} catch (RuntimeException e) {
			if (!loggedFailure) {
				loggedFailure = true;
				MainRegistry.LOGGER.error("[HBM-M] Item-Renderer für {} fehlgeschlagen", item, e);
			}
		} finally {
			RENDERING.remove();
			buffers.flushTo(collector);
			RecordingBufferSource.setCurrentCollector(previous);
		}
	}

	/** Full block space as in the legacy BEWLRs (for GUI scaling/picking). */
	@Override
	public void getExtents(Consumer<Vector3fc> consumer) {
		consumer.accept(new Vector3f(0.0F, 0.0F, 0.0F));
		consumer.accept(new Vector3f(1.0F, 1.0F, 1.0F));
	}

	public record Unbaked() implements SpecialModelRenderer.Unbaked<Argument> {
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<Argument> bake(SpecialModelRenderer.BakingContext context) {
			return INSTANCE;
		}

		@Override
		public MapCodec<? extends SpecialModelRenderer.Unbaked<Argument>> type() {
			return MAP_CODEC;
		}
	}
}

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
 * [26.x] {@code SpecialModelRenderer}, der den alten BEWLR des Items ({@link IClientItemExtensions#getCustomRenderer()})
 * aufruft. Item-Definitionen nutzen ihn als {@code {"type": "minecraft:special", "base": …, "model": {"type":
 * "hbm_m:legacy_bewlr"}}}. Den {@link ItemDisplayContext} reicht 26.x nicht mehr an Special-Renderer durch; ihn liefert
 * {@link #currentContext()} (gesetzt von {@code SpecialModelWrapperContextMixin} während {@code update}).
 */
public final class LegacyBewlrSpecialRenderer implements SpecialModelRenderer<LegacyBewlrSpecialRenderer.Argument> {

	public static final LegacyBewlrSpecialRenderer INSTANCE = new LegacyBewlrSpecialRenderer();

	private static final ThreadLocal<ItemDisplayContext> CONTEXT = ThreadLocal.withInitial(() -> ItemDisplayContext.NONE);
	/** Item, dessen BEWLR gerade auf diesem Thread läuft; {@code null} außerhalb eines BEWLR-Aufrufs. */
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
		// Derselbe BEWLR noch einmal (z. B. ItemRenderer.render mit dem eigenen Stack): ohne Abbruch Endlos-Rekursion.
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

	/** Ganzer Block-Raum wie bei den alten BEWLRs (für GUI-Skalierung/Picking). */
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

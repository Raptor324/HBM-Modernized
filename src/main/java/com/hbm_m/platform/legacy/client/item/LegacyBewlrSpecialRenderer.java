package com.hbm_m.platform.legacy.client.item;

import java.util.function.Consumer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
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
	private static final ThreadLocal<ItemTransforms> TRANSFORMS = ThreadLocal.withInitial(() -> ItemTransforms.NO_TRANSFORMS);
	private static ItemTransforms active = ItemTransforms.NO_TRANSFORMS;
	private static boolean loggedFailure;

	public record Argument(ItemStack stack, ItemDisplayContext context, ItemTransforms transforms) {
	}

	public static void setCurrentContext(ItemDisplayContext context, ItemTransforms transforms) {
		CONTEXT.set(context == null ? ItemDisplayContext.NONE : context);
		TRANSFORMS.set(transforms == null ? ItemTransforms.NO_TRANSFORMS : transforms);
	}

	public static ItemDisplayContext currentContext() {
		return CONTEXT.get();
	}

	/** Display-Werte des Basismodells für den gerade zeichnenden BEWLR ({@code resolveDisplayTransforms}). */
	public static ItemTransforms activeTransforms() {
		return active;
	}

	@Override
	public Argument extractArgument(ItemStack stack) {
		return new Argument(stack.copy(), currentContext(), TRANSFORMS.get());
	}

	/**
	 * 26.x hat das Display des Basismodells schon angewandt. Die alten BEWLRs erwarten die Lage davor (nur
	 * {@code T(-0.5)}) und wenden es selbst an ({@code HbmItemDisplayWrapper} der alten Versionen); ohne das Herausrechnen
	 * käme es doppelt. Liefert false bei nicht umkehrbarem Display (Skalierung 0): dann ist das Item unsichtbar.
	 */
	private static boolean undoDisplay(Argument argument, PoseStack poseStack) {
		ItemTransform display = argument.transforms().getTransform(argument.context());
		if (display == ItemTransform.NO_TRANSFORM) {
			return true;
		}
		PoseStack.Pose applied = new PoseStack.Pose();
		display.apply(argument.context().leftHand(), applied);
		Matrix4f undo = new Matrix4f(applied.pose());
		if (Math.abs(undo.determinant()) < 1.0E-9F) {
			return false;
		}
		// Normalen getrennt: mulPose(Matrix4f) berechnete sie samt GUI-Skalierung neu, viele Renderer normieren aber nicht
		// (zu kurze Normalen = zu dunkel).
		PoseStack.Pose pose = poseStack.last();
		pose.pose().mul(undo.invert().translate(-0.5F, -0.5F, -0.5F));
		Matrix3f normal = pose.normal().mul(new Matrix3f(applied.normal()).invert());
		normal.scale(1.0F / (float) Math.cbrt(Math.abs(normal.determinant())));
		return true;
	}

	@Override
	public void submit(Argument argument, PoseStack poseStack, SubmitNodeCollector collector, int light, int overlay,
			boolean glint, int outlineColor) {
		if (argument == null || argument.stack().isEmpty()) {
			return;
		}
		BlockEntityWithoutLevelRenderer renderer = LegacyItemRenderers.rendererFor(argument.stack().getItem());
		if (renderer == null) {
			return;
		}
		RecordingBufferSource buffers = RecordingBufferSource.acquire(collector);
		SubmitNodeCollector previous = RecordingBufferSource.currentCollector();
		RecordingBufferSource.setCurrentCollector(collector);
		ItemTransforms previousTransforms = active;
		active = argument.transforms();
		poseStack.pushPose();
		try {
			if (undoDisplay(argument, poseStack)) renderer.renderByItem(argument.stack(), argument.context(), poseStack, buffers, light, overlay);
		} catch (RuntimeException e) {
			if (!loggedFailure) {
				loggedFailure = true;
				MainRegistry.LOGGER.error("[HBM-M] Item-Renderer für {} fehlgeschlagen", argument.stack().getItem(), e);
			}
		} finally {
			poseStack.popPose();
			active = previousTransforms;
			buffers.flushTo(collector);
			RecordingBufferSource.release(buffers);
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

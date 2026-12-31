package com.hbm_m.platform.legacy.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * [26.x] {@code Font#drawInBatch(text, x, y, color, shadow, Matrix4f, MultiBufferSource, DisplayMode, bg, light)} from
 * 1.21.1. In-world text in 26.x goes through {@code SubmitNodeCollector#submitText}; the target is the active
 * legacy renderer's collector ({@link RecordingBufferSource#currentCollector()}). Rule {@code mc26_draw_in_batch}.
 */
public final class LegacyFont {

	private LegacyFont() {}

	public static int drawInBatch(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f pose,
			Object buffers, Font.DisplayMode mode, int background, int light) {
		return drawInBatch(font, FormattedCharSequence.forward(text, net.minecraft.network.chat.Style.EMPTY), x, y, color,
				shadow, pose, buffers, mode, background, light);
	}

	public static int drawInBatch(Font font, Component text, float x, float y, int color, boolean shadow, Matrix4f pose,
			Object buffers, Font.DisplayMode mode, int background, int light) {
		return drawInBatch(font, text.getVisualOrderText(), x, y, color, shadow, pose, buffers, mode, background, light);
	}

	public static int drawInBatch(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow,
			Matrix4f pose, Object buffers, Font.DisplayMode mode, int background, int light) {
		// Callers from 26.x events pass the SubmitNodeCollector directly instead of a MultiBufferSource.
		SubmitNodeCollector collector = buffers instanceof SubmitNodeCollector direct ? direct : RecordingBufferSource.currentCollector();
		if (collector != null) {
			PoseStack stack = new PoseStack();
			stack.last().pose().set(pose);
			collector.submitText(stack, x, y, text, shadow, mode, light, withAlpha(color), background, 0);
		}
		return (int) x + font.width(text);
	}

	/** 1.21.1 filled in missing alpha ({@code Font#adjustColor}); many callers pass RGB without alpha. */
	private static int withAlpha(int color) {
		return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color;
	}
}

package com.hbm_m.platform.legacy.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.renderpearl.api.vertex.VertexFormat;

/**
 * [26.x] {@code Tesselator} aus 1.21.1 ({@code getInstance().begin(mode, format)}): liefert einen echten
 * {@link BufferBuilder} über einen gemeinsamen Puffer. Gezeichnet wird über {@link BufferUploader}.
 * Stonecutter ersetzt den Import (Regel {@code mc26_immediate}).
 */
public final class Tesselator {

	private static final Tesselator INSTANCE = new Tesselator();

	private final ByteBufferBuilder buffer = new ByteBufferBuilder(786432);
	private BufferBuilder last;

	private Tesselator() {}

	public static Tesselator getInstance() {
		return INSTANCE;
	}

	public BufferBuilder begin(LegacyVertexMode mode, VertexFormat format) {
		last = new BufferBuilder(buffer, mode.topology(), format);
		return last;
	}

	/** 1.20.1-Form ({@code getBuilder()} + {@code begin}); liefert den zuletzt begonnenen Builder. */
	public BufferBuilder getBuilder() {
		return last;
	}

	public void clear() {
		buffer.clear();
	}
}

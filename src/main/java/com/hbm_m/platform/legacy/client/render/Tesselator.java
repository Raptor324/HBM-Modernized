package com.hbm_m.platform.legacy.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;

/**
 * [26.x] {@code Tesselator} from 1.21.1 ({@code getInstance().begin(mode, format)}): provides a real
 * {@link BufferBuilder} backed by a shared buffer. Drawing goes through {@link BufferUploader}.
 * Stonecutter replaces the import (rule {@code mc26_immediate}).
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

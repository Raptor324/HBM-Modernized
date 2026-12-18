package com.hbm_m.platform.legacy.client.render;

import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;

import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.vertex.MeshData;

/**
 * [26.x] {@code BufferUploader} aus 1.21.1. 26.x zeichnet nicht mehr sofort: GUI-Elemente werden gesammelt und später
 * gerendert, die Welt läuft über RenderPipelines. {@link #drawWithShader} verwirft das Mesh deshalb vorerst
 * (einmaliger Hinweis im Log). TODO(26.x): pro Aufrufer eine RenderPipeline bzw. ein GUI-Element. Regel
 * {@code mc26_immediate}.
 */
public final class BufferUploader {

	private static final AtomicBoolean WARNED = new AtomicBoolean();

	private BufferUploader() {}

	public static void drawWithShader(@Nullable MeshData mesh) {
		if (mesh == null) return;
		try {
			// GUI-Durchgang: als GuiElementRenderState abgeben (siehe LegacyGuiMesh).
			if (LegacyGuiMesh.submit(mesh)) return;
			// Welt: in den Collector des laufenden Legacy-Renderers (BER/Entity), siehe LegacyWorldMesh.
			if (LegacyWorldMesh.submit(mesh)) return;
		} finally {
			mesh.close();
		}
		if (WARNED.compareAndSet(false, true)) {
			MainRegistry.LOGGER.warn("[26.x] Immediate-Mode-Zeichnen ohne GUI-Durchgang und ohne Legacy-Renderer (BufferUploader.drawWithShader) ist noch "
					+ "nicht portiert (z. B. Skybox, Level-Stage-Listener); diese Aufrufe bleiben leer.");
		}
	}

	public static void draw(@Nullable MeshData mesh) {
		drawWithShader(mesh);
	}

	public static void invalidate() {}

	public static void reset() {}
}

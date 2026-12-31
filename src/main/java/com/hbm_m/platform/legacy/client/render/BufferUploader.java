package com.hbm_m.platform.legacy.client.render;

import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;

import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.vertex.MeshData;

/**
 * [26.x] {@code BufferUploader} from 1.21.1. 26.x no longer draws immediately: GUI elements are collected and rendered
 * later, and world rendering uses RenderPipelines. {@link #drawWithShader} therefore discards the mesh for now
 * (one-time log notice). TODO(26.x): one RenderPipeline or GUI element per caller. Rule
 * {@code mc26_immediate}.
 */
public final class BufferUploader {

	private static final AtomicBoolean WARNED = new AtomicBoolean();

	private BufferUploader() {}

	public static void drawWithShader(@Nullable MeshData mesh) {
		if (mesh == null) return;
		try {
			// GUI pass: submit as GuiElementRenderState (see LegacyGuiMesh).
			if (LegacyGuiMesh.submit(mesh)) return;
			// World: into the active legacy renderer's collector (BER/Entity), see LegacyWorldMesh.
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

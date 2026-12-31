package com.hbm_m.platform.legacy.client;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.RenderType;

/**
 * [26.x] Replacement for the removed {@code net.minecraft.client.renderer.MultiBufferSource}.
 *
 * <p>26.x no longer draws immediately, instead collecting submissions via {@code SubmitNodeCollector}.
 * Stonecutter redirects the old import to this interface (rule {@code mc26_multibuffersource});
 * the {@link RecordingBufferSource} implementation records the vertices and forwards them to the
 * collector via {@code submitCustomGeometry}.
 */
public interface MultiBufferSource {

    VertexConsumer getBuffer(RenderType renderType);

    /** {@code MultiBufferSource.immediate(buffer)} from 1.21.1: recording buffer (argument is ignored). */
    static BufferSource immediate(Object buffer) {
        return new BufferSource();
    }

    /** Counterpart to {@code MultiBufferSource.BufferSource}: here just a recording buffer. */
    class BufferSource extends RecordingBufferSource {
        public void endBatch() {
            flushToCurrent();
        }

        public void endBatch(RenderType renderType) {
            flushToCurrent();
        }

        public void endLastBatch() {
            flushToCurrent();
        }
    }
}

package com.hbm_m.client.render.shader;

import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GLCapabilities;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Single-frame diagnostic for the DH depth blit ({@code dh_depth_blit.fsh}).
 *
 * <p>The blit is a silent failure point: if its decode formula or clip planes
 * mismatch, every terrain fragment is discarded and the main depth buffer stays
 * at sky depth (1.0). On first execution per session (or every frame with
 * {@code -Dhbm.dhDepthBlitDiag=every}, disabled via {@code =off}), this class
 * copies a centered 64x64 patch of DH's {@code DEPTH32F} texture, runs the
 * shader's decode and discard logic on CPU, and warns if all terrain texels are
 * discarded or collapse near {@code dhNear}.</p>
 */
public final class DhDepthBlitDiag {

    private DhDepthBlitDiag() {}

    private static final int SAMPLE = 64;
    private static boolean done;
    private static boolean failed;

    /**
     * Called right AFTER a successful dh_depth_blit draw (both the vanilla
     * DhDepthCopy path and the Iris RawDhDepthCopy path). Analyzes the blit's
     * INPUT texture - the same texels the shader just consumed. Never throws,
     * never breaks the render.
     */
    public static void onBlitRan(int dhDepthTex, float dhNear, float dhFar, boolean reverseZ, float fadeMaskDist) {
        if (failed || dhDepthTex <= 0 || dhNear <= 0.0F || dhFar <= dhNear) {
            return;
        }
        String mode = System.getProperty("hbm.dhDepthBlitDiag", "once");
        if ("off".equalsIgnoreCase(mode) || "false".equalsIgnoreCase(mode)) {
            return;
        }
        if (!"every".equalsIgnoreCase(mode)) {
            if (done) {
                return;
            }
            done = true;
        }
        try {
            sampleAndReport(dhDepthTex, dhNear, dhFar, reverseZ, fadeMaskDist);
        } catch (Throwable t) {
            failed = true; // diagnostics latch: never interfere with rendering
            MainRegistry.LOGGER.warn("DhDepthBlitDiag: failed - diagnostics disabled:", t);
        }
    }

    private static void sampleAndReport(int dhDepthTex, float dhNear, float dhFar, boolean reverseZ, float fadeMaskDist) {
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int scratch = -1;
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, dhDepthTex);
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w <= 0 || h <= 0) {
                return;
            }
            int rw = Math.min(SAMPLE, w);
            int rh = Math.min(SAMPLE, h);
            int sx = Math.max(0, (w - rw) / 2);
            int sy = Math.max(0, (h - rh) / 2);

            GLCapabilities caps = GL.getCapabilities();
            if (caps == null || caps.glCopyImageSubData == 0L) {
                MainRegistry.LOGGER.info("DhDepthBlitDiag: glCopyImageSubData unavailable on this GL context - sample skipped");
                return;
            }
            for (int _e = 0; _e < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; _e++) { /* clear stale */ }
            scratch = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, scratch);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, rw, rh, 0,
                    GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL43.glCopyImageSubData(dhDepthTex, GL11.GL_TEXTURE_2D, 0, sx, sy, 0,
                    scratch, GL11.GL_TEXTURE_2D, 0, 0, 0, 0, rw, rh, 1);
            if (GL11.glGetError() != GL11.GL_NO_ERROR) {
                MainRegistry.LOGGER.info("DhDepthBlitDiag: glCopyImageSubData failed - sample skipped");
                return;
            }

            FloatBuffer buf = ByteBuffer.allocateDirect(rw * rh * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, buf);
            if (GL11.glGetError() != GL11.GL_NO_ERROR) {
                MainRegistry.LOGGER.info("DhDepthBlitDiag: glGetTexImage failed - sample skipped");
                return;
            }

            int total = rw * rh, sky = 0, fade = 0, write = 0, nearCollapsed = 0;
            float maxDecoded = 0.0F;
            var depthRow = com.hbm_m.client.compat.dh.DhClientState.depthRow();
            boolean hasDepthRow = (depthRow.x() != 0.0F || depthRow.y() != 0.0F || depthRow.z() != 0.0F || depthRow.w() != 0.0F);
            float invDhFar = 1.0F / dhFar;
            for (int py = 0; py < rh; py++) {
                float uvY = (sy + py + 0.5F) / (float) h;
                float ndcY = uvY * 2.0F - 1.0F;
                for (int px = 0; px < rw; px++) {
                    float d = buf.get(py * rw + px);
                    // Exact match to dh_depth_blit.fsh clear/sky discard & depthRow decode.
                    if (reverseZ ? d <= 0.0F : d >= 1.0F) {
                        sky++;
                        continue;
                    }
                    float dist;
                    if (hasDepthRow) {
                        float uvX = (sx + px + 0.5F) / (float) w;
                        float ndcX = uvX * 2.0F - 1.0F;
                        float ndcZ = d * 2.0F - 1.0F;
                        float invW = depthRow.x() * ndcX + depthRow.y() * ndcY + depthRow.z() * ndcZ + depthRow.w();
                        if (invW <= invDhFar) {
                            sky++;
                            continue;
                        }
                        dist = 1.0F / invW;
                    } else if (reverseZ) {
                        float ndc = d * 2.0F - 1.0F;
                        float denom = dhNear + ndc * (dhFar - dhNear);
                        dist = denom > 1.0e-6F ? dhNear * dhFar / denom : dhFar;
                    } else {
                        float ndc = d * 2.0F - 1.0F;
                        float denom = (dhFar + dhNear) - ndc * (dhFar - dhNear);
                        dist = denom > 1.0e-6F ? 2.0F * dhFar * dhNear / denom : dhFar;
                    }
                    if (fadeMaskDist > 0.0F && dist < fadeMaskDist) {
                        fade++;
                    } else {
                        write++;
                        if (dist < dhNear * 3.0F) {
                            nearCollapsed++;
                        }
                        maxDecoded = Math.max(maxDecoded, dist);
                    }
                }
            }

            int terrain = total - sky;
            MainRegistry.LOGGER.info("DhDepthBlitDiag: {}x{} sample of DH DEPTH32F @({},{}) (near={}, far={}, reverseZ={}, fadeMask={}): total={} sky/unwritten={} fade-mask-discard={} would-write={} (maxWrittenDist={})",
                    rw, rh, sx, sy, dhNear, dhFar, reverseZ, fadeMaskDist, total, sky, fade, write, (int) maxDecoded);
            if (terrain > 0 && write == 0) {
                MainRegistry.LOGGER.warn("DhDepthBlitDiag: ZERO fragments would be written ({} terrain texels, all discarded by the fade mask) - the DH->main depth copy is a silent NO-OP; check dh_depth_blit.fsh decode/uniforms", terrain);
            } else if (write > 0 && nearCollapsed == write) {
                MainRegistry.LOGGER.warn("DhDepthBlitDiag: all {} written texels decoded below {} blocks (3*near) - decode collapse signature (wrong convention/planes?)", write, (int) (dhNear * 3.0F));
            }
        } finally {
            if (scratch != -1) {
                GL11.glDeleteTextures(scratch);
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GlStateManager._activeTexture(prevActive);
            for (int _e = 0; _e < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; _e++) { /* clear stale */ }
        }
    }
}

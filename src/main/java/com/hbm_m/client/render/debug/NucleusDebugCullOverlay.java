package com.hbm_m.client.render.debug;

import com.hbm_m.client.render.cache.RenderCacheManager;
import com.hbm_m.config.ModClothConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL44;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Debug-cull HUD overlay: captures projected 2D AABBs and Hi-Z depth telemetry
 * (objMinZ, hizMaxZ, mip, culled/visible) from the GPU cull compute shaders
 * into a small SSBO (binding 5) and renders them over the HUD when
 * {@link ModClothConfig#isDebugCullRender()} is enabled.
 */
@OnlyIn(Dist.CLIENT)
public final class NucleusDebugCullOverlay {

    public static final int SSBO_BINDING = 5;
    public static final int MAX_RECORDS = 512;
    public static final int RECORD_FLOATS = 8;
    private static final int HEADER_BYTES = 16;
    private static final int BUFFER_BYTES = HEADER_BYTES + MAX_RECORDS * RECORD_FLOATS * 4;

    private static int ssboId = -1;
    private static final ByteBuffer ZERO_HEADER = BufferUtils.createByteBuffer(HEADER_BYTES);
    private static ByteBuffer readBuf;

    private static final float[] snapshotData = new float[MAX_RECORDS * RECORD_FLOATS];
    private static int snapshotTotalCount = 0;
    private static int snapshotTotalCulled = 0;
    private static int snapshotTotalVisible = 0;
    private static int snapshotCount = 0;

    static {
        RenderCacheManager.register(reason -> releaseGlResources());
    }

    private NucleusDebugCullOverlay() {}

    public static void releaseGlResources() {
        Runnable task = () -> {
            if (ssboId > 0) {
                GL15.glDeleteBuffers(ssboId);
                ssboId = -1;
            }
            readBuf = null;
            snapshotTotalCount = 0;
            snapshotTotalCulled = 0;
            snapshotTotalVisible = 0;
            snapshotCount = 0;
        };
        if (RenderSystem.isOnRenderThread()) {
            task.run();
        } else {
            RenderSystem.recordRenderCall(task::run);
        }
    }

    public static void beginFrame() {
        if (!ModClothConfig.isDebugCullRender()) {
            snapshotTotalCount = 0;
            snapshotTotalCulled = 0;
            snapshotTotalVisible = 0;
            snapshotCount = 0;
            return;
        }
        if (ssboId <= 0) {
            ssboId = GL15.glGenBuffers();
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, ssboId);
            GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, BUFFER_BYTES, GL15.GL_DYNAMIC_READ);
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        }
        ZERO_HEADER.clear();
        ZERO_HEADER.putInt(0, 0);
        ZERO_HEADER.putInt(4, 0);
        ZERO_HEADER.putInt(8, 0);
        ZERO_HEADER.putInt(12, 0);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, ssboId);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0L, ZERO_HEADER);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, SSBO_BINDING, ssboId);
    }

    public static void bindIfActive() {
        if (ModClothConfig.isDebugCullRender() && ssboId > 0) {
            GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, SSBO_BINDING, ssboId);
        }
    }

    public static void captureEndOfLevel() {
        if (!ModClothConfig.isDebugCullRender() || ssboId <= 0) {
            snapshotTotalCount = 0;
            snapshotTotalCulled = 0;
            snapshotTotalVisible = 0;
            snapshotCount = 0;
            return;
        }
        GL42.glMemoryBarrier(GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL44.GL_BUFFER_UPDATE_BARRIER_BIT);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, ssboId);
        if (readBuf == null) {
            readBuf = ByteBuffer.allocateDirect(BUFFER_BYTES).order(ByteOrder.nativeOrder());
        }
        readBuf.clear();
        GL15.glGetBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0L, readBuf);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, SSBO_BINDING, 0);

        readBuf.order(ByteOrder.nativeOrder());
        int total = readBuf.getInt(0);
        if (total < 0) {
            total = 0;
        }
        int count = Math.min(total, MAX_RECORDS);
        snapshotTotalCount = total;
        snapshotTotalCulled = Math.max(0, readBuf.getInt(4));
        snapshotTotalVisible = Math.max(0, readBuf.getInt(8));
        snapshotCount = count;
        for (int i = 0; i < count * RECORD_FLOATS; i++) {
            snapshotData[i] = readBuf.getFloat(i * 4 + HEADER_BYTES);
        }
    }

    public static void renderHud(GuiGraphics gfx, int guiW, int guiH) {
        if (!ModClothConfig.isDebugCullRender() || snapshotCount <= 0 || guiW <= 0 || guiH <= 0) {
            return;
        }

        int cx = guiW / 2;
        int cy = guiH / 2;
        int bestIdx = -1;
        long bestArea = Long.MAX_VALUE;

        for (int i = 0; i < snapshotCount; i++) {
            int base = i * RECORD_FLOATS;
            float uvMinX = snapshotData[base];
            float uvMinY = snapshotData[base + 1];
            float uvMaxX = snapshotData[base + 2];
            float uvMaxY = snapshotData[base + 3];
            boolean culled = snapshotData[base + 7] > 0.5f;

            int x0 = clamp((int) (uvMinX * guiW), 0, guiW - 1);
            int x1 = clamp((int) (uvMaxX * guiW), 0, guiW - 1);
            int y0 = clamp((int) ((1.0f - uvMaxY) * guiH), 0, guiH - 1);
            int y1 = clamp((int) ((1.0f - uvMinY) * guiH), 0, guiH - 1);
            if (x1 <= x0) {
                x1 = Math.min(x0 + 1, guiW);
            }
            if (y1 <= y0) {
                y1 = Math.min(y0 + 1, guiH);
            }

            int color = culled ? 0xBB00FF44 : 0xBBFF3322;
            drawRectOutline(gfx, x0, y0, x1, y1, 1, color);

            if (cx >= x0 && cx <= x1 && cy >= y0 && cy <= y1) {
                long area = (long) (x1 - x0) * (long) (y1 - y0);
                if (area < bestArea) {
                    bestArea = area;
                    bestIdx = i;
                }
            }
        }

        if (bestIdx >= 0) {
            int base = bestIdx * RECORD_FLOATS;
            int x0 = clamp((int) (snapshotData[base] * guiW), 0, guiW - 1);
            int x1 = clamp((int) (snapshotData[base + 2] * guiW), 0, guiW - 1);
            int y0 = clamp((int) ((1.0f - snapshotData[base + 3]) * guiH), 0, guiH - 1);
            int y1 = clamp((int) ((1.0f - snapshotData[base + 1]) * guiH), 0, guiH - 1);
            drawRectOutline(gfx, x0, y0, Math.max(x1, x0 + 1), Math.max(y1, y0 + 1), 2, 0xFF00FFFF);
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        String line1 = String.format("Hi-Z Debug | tested: %d | culled: %d | visible: %d",
                snapshotTotalCount, snapshotTotalCulled, snapshotTotalVisible);
        String line2 = null;
        String line3 = null;
        if (bestIdx >= 0) {
            int base = bestIdx * RECORD_FLOATS;
            float objMinZ = snapshotData[base + 4];
            float hizMaxZ = snapshotData[base + 5];
            int mip = Math.round(snapshotData[base + 6]);
            boolean culled = snapshotData[base + 7] > 0.5f;
            float diff = objMinZ - hizMaxZ;
            line2 = String.format("Target: objMinZ=%.6f  hizMaxZ=%.6f  diff=%+.6f  mip=%d  [%s]",
                    objMinZ, hizMaxZ, diff, mip, culled ? "CULLED" : "VISIBLE");
            int wPx = Math.max(1, (int) ((snapshotData[base + 2] - snapshotData[base]) * guiW));
            int hPx = Math.max(1, (int) ((snapshotData[base + 3] - snapshotData[base + 1]) * guiH));
            line3 = String.format("2D AABB: %dx%d px (gui)", wPx, hPx);
        }

        int panelW = font.width(line1);
        if (line2 != null) {
            panelW = Math.max(panelW, font.width(line2));
        }
        if (line3 != null) {
            panelW = Math.max(panelW, font.width(line3));
        }
        int lines = line2 != null ? 3 : 1;
        int panelH = lines * 10 + 6;
        gfx.fill(4, 4, 4 + panelW + 8, 4 + panelH, 0xB0000000);
        gfx.drawString(font, line1, 8, 7, 0xFFFFFFFF, false);
        if (line2 != null) {
            int base = bestIdx * RECORD_FLOATS;
            boolean culled = snapshotData[base + 7] > 0.5f;
            gfx.drawString(font, line2, 8, 17, culled ? 0xFF55FF55 : 0xFFFF6644, false);
            gfx.drawString(font, line3, 8, 27, 0xFF00FFFF, false);
        }
    }

    private static void drawRectOutline(GuiGraphics gfx, int x0, int y0, int x1, int y1, int t, int color) {
        gfx.fill(x0, y0, x1, y0 + t, color);
        gfx.fill(x0, y1 - t, x1, y1, color);
        gfx.fill(x0, y0, x0 + t, y1, color);
        gfx.fill(x1 - t, y0, x1, y1, color);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}

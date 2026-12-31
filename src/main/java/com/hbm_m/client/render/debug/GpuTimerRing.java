package com.hbm_m.client.render.debug;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLCapabilities;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Non-blocking 6-frame ring buffer of OpenGL {@code GL33.glQueryCounter(id, GL33.GL_TIMESTAMP)}
 * pairs. Never uses {@code glBeginQuery(GL_TIME_ELAPSED)} (which conflicts with Iris/Oculus)
 * and never blocks waiting for GPU results.
 */
@OnlyIn(Dist.CLIENT)
final class GpuTimerRing {

    static final int RING_SIZE = 6;
    private static final int SCOPE_COUNT = NucleusRenderProfiler.GpuScope.values().length;
    private static final int INITIAL_SPANS = 32;
    private static final int MAX_SPANS_PER_SLOT = 512;

    private static final class FrameSlot {
        long frameIndex = -1L;
        int allocatedSpans = 0;
        int spanCount = 0;
        int[] spanScope = new int[INITIAL_SPANS];
        int[] startQ = new int[INITIAL_SPANS];
        int[] endQ = new int[INITIAL_SPANS];
        boolean[] closed = new boolean[INITIAL_SPANS];
        final int[] activeSpanForScope = new int[SCOPE_COUNT];
        final int[] scopeDepth = new int[SCOPE_COUNT];
        boolean pending = false;

        FrameSlot() {
            java.util.Arrays.fill(activeSpanForScope, -1);
        }
    }

    private final FrameSlot[] ring = new FrameSlot[RING_SIZE];
    private boolean initialized = false;
    private boolean supported = false;
    private int writeCursor = 0;
    private int activeSlot = -1;
    private long overruns = 0L;
    private boolean queryHealthChecked = false;
    private boolean anyResolved = false;

    GpuTimerRing() {
        for (int i = 0; i < RING_SIZE; i++) {
            ring[i] = new FrameSlot();
        }
    }

    boolean isSupported() {
        return supported;
    }

    long overruns() {
        return overruns;
    }

    void resetSessionStats() {
        overruns = 0L;
        queryHealthChecked = false;
        anyResolved = false;
    }

    void initIfNeeded() {
        if (initialized || !RenderSystem.isOnRenderThread()) return;
        initialized = true;
        try {
            GLCapabilities caps = GL.getCapabilities();
            supported = caps != null && (caps.OpenGL33 || caps.GL_ARB_timer_query)
                    && caps.glQueryCounter != 0L && caps.glGetQueryObjectui64v != 0L;
            if (!supported) return;
            for (FrameSlot slot : ring) {
                for (int i = 0; i < INITIAL_SPANS; i++) {
                    slot.startQ[i] = GL15.glGenQueries();
                    slot.endQ[i] = GL15.glGenQueries();
                    slot.closed[i] = false;
                }
                slot.allocatedSpans = INITIAL_SPANS;
                slot.spanCount = 0;
                java.util.Arrays.fill(slot.activeSpanForScope, -1);
                java.util.Arrays.fill(slot.scopeDepth, 0);
                slot.pending = false;
                slot.frameIndex = -1L;
            }
        } catch (Throwable ignored) {
            supported = false;
        }
    }

    /** Polls ready ring slots without blocking and reserves a free slot for {@code frameIndex}. */
    List<Map<String, Object>> pollAndBeginFrame(long frameIndex, ProfilerSummaryBuilder summary) {
        if (!initialized) initIfNeeded();
        if (!supported || !RenderSystem.isOnRenderThread()) {
            activeSlot = -1;
            return null;
        }

        List<Map<String, Object>> resolved = null;
        NucleusRenderProfiler.GpuScope[] scopes = NucleusRenderProfiler.GpuScope.values();

        // Poll oldest pending slot(s) non-blockingly
        for (int k = 0; k < RING_SIZE; k++) {
            int idx = (writeCursor + k) % RING_SIZE;
            FrameSlot slot = ring[idx];
            if (!slot.pending) continue;
            boolean allReady = true;
            for (int i = 0; i < slot.spanCount; i++) {
                if (slot.closed[i]) {
                    if (GL15.glGetQueryObjecti(slot.endQ[i], GL15.GL_QUERY_RESULT_AVAILABLE) != GL11.GL_TRUE) {
                        allReady = false;
                        break;
                    }
                }
            }
            if (!allReady) break;

            long[] totalsUs = new long[SCOPE_COUNT];
            boolean[] seen = new boolean[SCOPE_COUNT];
            for (int i = 0; i < slot.spanCount; i++) {
                if (slot.closed[i]) {
                    long startNs = GL33.glGetQueryObjectui64(slot.startQ[i], GL15.GL_QUERY_RESULT);
                    long endNs = GL33.glGetQueryObjectui64(slot.endQ[i], GL15.GL_QUERY_RESULT);
                    long us = endNs >= startNs ? (endNs - startNs) / 1000L : 0L;
                    int sOrd = slot.spanScope[i];
                    totalsUs[sOrd] += us;
                    seen[sOrd] = true;
                }
                slot.closed[i] = false;
            }
            Map<String, Object> map = new LinkedHashMap<>(SCOPE_COUNT + 1);
            map.put("forFrame", slot.frameIndex);
            for (int s = 0; s < SCOPE_COUNT; s++) {
                if (seen[s]) {
                    String name = scopes[s].name();
                    map.put(name, totalsUs[s]);
                    if (summary != null) {
                        summary.recordGpuScope(name, totalsUs[s]);
                    }
                }
            }
            anyResolved = true;
            slot.spanCount = 0;
            java.util.Arrays.fill(slot.activeSpanForScope, -1);
            java.util.Arrays.fill(slot.scopeDepth, 0);
            slot.pending = false;
            if (resolved == null) {
                resolved = new ArrayList<>(2);
            }
            resolved.add(map);
        }

        FrameSlot next = ring[writeCursor];
        if (next.pending) {
            overruns++;
            activeSlot = -1;
            if (!anyResolved && overruns >= RING_SIZE * 4L) {
                disableBrokenQueries("GPU timer queries never resolved after " + overruns + " ring overruns");
            }
        } else {
            next.frameIndex = frameIndex;
            next.spanCount = 0;
            java.util.Arrays.fill(next.activeSpanForScope, -1);
            java.util.Arrays.fill(next.scopeDepth, 0);
            activeSlot = writeCursor;
        }
        return resolved;
    }

    void beginScope(NucleusRenderProfiler.GpuScope scope) {
        if (!supported || activeSlot < 0 || scope == null || !RenderSystem.isOnRenderThread()) return;
        int ord = scope.ordinal();
        FrameSlot slot = ring[activeSlot];
        if (slot.scopeDepth[ord] > 0) {
            slot.scopeDepth[ord]++;
            return;
        }
        if (slot.spanCount >= MAX_SPANS_PER_SLOT) return;
        if (slot.spanCount >= slot.allocatedSpans) {
            int newCap = Math.min(MAX_SPANS_PER_SLOT, Math.max(slot.allocatedSpans * 2, INITIAL_SPANS));
            slot.spanScope = java.util.Arrays.copyOf(slot.spanScope, newCap);
            slot.startQ = java.util.Arrays.copyOf(slot.startQ, newCap);
            slot.endQ = java.util.Arrays.copyOf(slot.endQ, newCap);
            slot.closed = java.util.Arrays.copyOf(slot.closed, newCap);
            for (int i = slot.allocatedSpans; i < newCap; i++) {
                slot.startQ[i] = GL15.glGenQueries();
                slot.endQ[i] = GL15.glGenQueries();
            }
            slot.allocatedSpans = newCap;
        }
        int spanIdx = slot.spanCount++;
        slot.spanScope[spanIdx] = ord;
        slot.closed[spanIdx] = false;
        slot.activeSpanForScope[ord] = spanIdx;
        slot.scopeDepth[ord] = 1;
        if (!queryHealthChecked) {
            for (int i = 0; i < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) { /* clear stale */ }
        }
        GL33.glQueryCounter(slot.startQ[spanIdx], GL33.GL_TIMESTAMP);
        if (!queryHealthChecked) {
            queryHealthChecked = true;
            int err = GL11.glGetError();
            if (err != GL11.GL_NO_ERROR) {
                slot.spanCount--;
                slot.activeSpanForScope[ord] = -1;
                slot.scopeDepth[ord] = 0;
                disableBrokenQueries("glQueryCounter(GL_TIMESTAMP) returned GL error 0x" + Integer.toHexString(err));
                return;
            }
        }
    }

    private void disableBrokenQueries(String reason) {
        supported = false;
        activeSlot = -1;
        deleteAllocatedQueries();
        com.hbm_m.main.MainRegistry.LOGGER.warn("[Nucleus Profiler] Disabling GPU timer queries for this session: {}", reason);
    }

    private void deleteAllocatedQueries() {
        for (FrameSlot slot : ring) {
            for (int i = 0; i < slot.allocatedSpans; i++) {
                if (slot.startQ[i] > 0) GL15.glDeleteQueries(slot.startQ[i]);
                if (slot.endQ[i] > 0) GL15.glDeleteQueries(slot.endQ[i]);
                slot.startQ[i] = 0;
                slot.endQ[i] = 0;
                slot.closed[i] = false;
            }
            slot.allocatedSpans = 0;
            slot.spanCount = 0;
            java.util.Arrays.fill(slot.activeSpanForScope, -1);
            java.util.Arrays.fill(slot.scopeDepth, 0);
            slot.pending = false;
        }
    }

    void endScope(NucleusRenderProfiler.GpuScope scope) {
        if (!supported || activeSlot < 0 || scope == null || !RenderSystem.isOnRenderThread()) return;
        int ord = scope.ordinal();
        FrameSlot slot = ring[activeSlot];
        if (slot.scopeDepth[ord] <= 0) return;
        if (--slot.scopeDepth[ord] > 0) return;
        int spanIdx = slot.activeSpanForScope[ord];
        if (spanIdx < 0 || slot.closed[spanIdx]) return;
        GL33.glQueryCounter(slot.endQ[spanIdx], GL33.GL_TIMESTAMP);
        slot.closed[spanIdx] = true;
        slot.activeSpanForScope[ord] = -1;
    }

    void endFrame() {
        if (activeSlot < 0) return;
        FrameSlot slot = ring[activeSlot];
        boolean any = false;
        for (int i = 0; i < slot.spanCount; i++) {
            if (slot.closed[i]) {
                any = true;
                break;
            }
        }
        if (any) {
            slot.pending = true;
            writeCursor = (writeCursor + 1) % RING_SIZE;
        } else {
            slot.spanCount = 0;
        }
        java.util.Arrays.fill(slot.activeSpanForScope, -1);
        java.util.Arrays.fill(slot.scopeDepth, 0);
        activeSlot = -1;
    }

    void releaseGlQueries() {
        if (!initialized) return;
        Runnable task = () -> {
            deleteAllocatedQueries();
            initialized = false;
            activeSlot = -1;
            writeCursor = 0;
        };
        if (RenderSystem.isOnRenderThread()) {
            task.run();
        } else {
            RenderSystem.recordRenderCall(task::run);
        }
    }
}

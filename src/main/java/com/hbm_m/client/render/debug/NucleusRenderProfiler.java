package com.hbm_m.client.render.debug;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.hbm_m.client.render.NucleusGpuBaker;
import com.hbm_m.client.render.cache.RenderCacheManager;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.opengl.GL11;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Nucleus "Mini RenderDoc" — Time-Series Performance Profiler.
 * Zero-overhead when idle (single {@code if (!recording) return;} guard on every hook).
 * Streams per-frame CPU/GPU timings, presence/culling counters, bake pass telemetry,
 * config diffs, and spike root-cause classifications asynchronously to
 * {@code logs/nucleus_capture/profile_<timestamp>.jsonl} and writes an aggregated
 * {@code profile_<timestamp>_summary.json} on stop.
 */
@OnlyIn(Dist.CLIENT)
public final class NucleusRenderProfiler {

    public enum GpuScope {
        GPU_FRAME_TOTAL,
        GPU_SHADOW_BAKE_EXPAND,
        GPU_SHADOW_BAKE_CULL,
        GPU_SHADOW_DRAW,
        GPU_MAIN_HIZ,
        GPU_MAIN_BAKE_EXPAND,
        GPU_MAIN_BAKE_CULL,
        GPU_MAIN_DRAW,
        GPU_MDI_HIZ,
        GPU_MDI_CULL,
        GPU_MDI_DRAW,
        GPU_TIER2_DRAW,
        GPU_TIER3_DRAW,
        GPU_POST_COMPOSITE
    }

    private static final int QUEUE_CAPACITY = 4096;
    private static final int CONFIG_POLL_INTERVAL_FRAMES = 30;
    private static final int ROLLING_DT_WINDOW = 31;
    private static final String STOP_SENTINEL = new String("__NUCLEUS_PROFILER_STOP__");

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson GSON_PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS");

    private static volatile boolean recording = false;

    private static final GpuTimerRing GPU_RING = new GpuTimerRing();
    private static final ProfilerFrameState FRAME = new ProfilerFrameState();

    private static ProfilerSummaryBuilder summary;
    private static RenderConfigSnapshot lastConfig;
    private static Map<String, Object> sessionEnv;
    private static String sessionId;
    private static String startIsoTs;
    private static long sessionStartMs;
    private static long maxDurationMs;
    private static long frameCounter;

    private static long lastFrameStartNs;
    private static long renderStartNs;
    private static long lastFrameEndNs;
    private static long clientTickStartNs;
    private static long clientTickAccumNs;
    private static int clientTicksAccum;
    private static boolean inFrame;

    private static long shadowPassStartNs;
    private static long shadowFlushStartNs;

    private static final long[] rollingDt = new long[ROLLING_DT_WINDOW];
    private static final long[] rollingSortScratch = new long[ROLLING_DT_WINDOW];
    private static int rollingDtIdx = 0;
    private static int rollingDtCount = 0;

    private static List<GarbageCollectorMXBean> gcBeans;
    private static long prevGcCount;
    private static long prevGcTimeMs;

    private static LinkedBlockingQueue<String> writeQueue;
    private static WriterLoop activeWriter;
    private static volatile long droppedLines;

    static {
        RenderCacheManager.register(reason -> GPU_RING.releaseGlQueries());
    }

    private NucleusRenderProfiler() {}

    public static boolean isRecording() {
        return recording;
    }

    public static Map<String, Object> captureRenderConfigMap() {
        return RenderConfigSnapshot.capture().toMap();
    }

    public static synchronized void toggle() {
        if (recording) {
            stop();
        } else {
            start(0);
        }
    }

    public static synchronized void start(int durationSec) {
        if (recording) {
            notifyPlayer(Component.literal("[Nucleus Profiler] Already recording: " + statusText())
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        try {
            File dir = new File(Minecraft.getInstance().gameDirectory, "logs/nucleus_capture");
            if (!dir.exists() && !dir.mkdirs()) {
                notifyPlayer(Component.literal("[Nucleus Profiler] Failed to create output directory: " + dir.getAbsolutePath())
                        .withStyle(ChatFormatting.RED));
                return;
            }

            sessionId = LocalDateTime.now().format(TS_FMT);
            startIsoTs = Instant.now().toString();
            sessionStartMs = System.currentTimeMillis();
            maxDurationMs = durationSec > 0 ? durationSec * 1000L : 0L;
            frameCounter = 0L;
            droppedLines = 0L;

            lastFrameStartNs = 0L;
            renderStartNs = 0L;
            lastFrameEndNs = 0L;
            clientTickStartNs = 0L;
            clientTickAccumNs = 0L;
            clientTicksAccum = 0;
            inFrame = false;
            shadowPassStartNs = 0L;
            shadowFlushStartNs = 0L;

            rollingDtIdx = 0;
            rollingDtCount = 0;
            Arrays.fill(rollingDt, 0L);

            GPU_RING.resetSessionStats();
            initGcBaseline();
            FRAME.reset();
            summary = new ProfilerSummaryBuilder();
            sessionEnv = captureEnvironment();

            RenderConfigSnapshot initSnap = RenderConfigSnapshot.capture();
            lastConfig = initSnap;

            File jsonlFile = new File(dir, "profile_" + sessionId + ".jsonl");
            File summaryFile = new File(dir, "profile_" + sessionId + "_summary.json");
            LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>(QUEUE_CAPACITY);
            writeQueue = queue;
            WriterLoop writerLoop = new WriterLoop(queue, jsonlFile, summaryFile);
            activeWriter = writerLoop;

            Thread writer = new Thread(
                    writerLoop,
                    "NucleusProfilerWriter-" + sessionId);
            writer.setDaemon(true);
            writer.start();

            Map<String, Object> startEvent = new LinkedHashMap<>(6);
            startEvent.put("type", "SESSION_START");
            startEvent.put("sessionId", sessionId);
            startEvent.put("startedAt", startIsoTs);
            startEvent.put("durationSec", durationSec);
            startEvent.put("environment", sessionEnv);
            startEvent.put("renderConfig", initSnap.toMap());
            enqueueLine(GSON.toJson(startEvent));

            recording = true;
            String durStr = durationSec > 0 ? (" for " + durationSec + "s") : " (manual stop via Ctrl+F9 or /nucleus profile stop)";
            notifyPlayer(Component.literal("[Nucleus Profiler] Recording started" + durStr + ": " + jsonlFile.getName())
                    .withStyle(ChatFormatting.AQUA));
        } catch (Throwable t) {
            recording = false;
            MainRegistry.LOGGER.error("[Nucleus Profiler] Failed to start recording", t);
            notifyPlayer(Component.literal("[Nucleus Profiler] Failed to start: " + t.getMessage())
                    .withStyle(ChatFormatting.RED));
        }
    }

    public static synchronized void stop() {
        if (!recording) {
            notifyPlayer(Component.literal("[Nucleus Profiler] Not currently recording.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        recording = false;
        inFrame = false;

        long elapsedMs = Math.max(0L, System.currentTimeMillis() - sessionStartMs);
        long overruns = GPU_RING.overruns();
        GPU_RING.releaseGlQueries();

        ProfilerSummaryBuilder localSummary = summary;
        summary = null;
        Map<String, Object> localEnv = sessionEnv;
        String localSessionId = sessionId;
        String localStartTs = startIsoTs;
        long localFrames = frameCounter;
        long localDropped = droppedLines;

        RenderConfigSnapshot finalSnap = lastConfig;
        try {
            finalSnap = RenderConfigSnapshot.capture();
            if (lastConfig != null && localSummary != null) {
                List<Map<String, Object>> diffs = finalSnap.diffAgainst(lastConfig);
                if (!diffs.isEmpty()) {
                    localSummary.recordConfigChange(localFrames, elapsedMs, diffs);
                    Map<String, Object> cfgEv = new LinkedHashMap<>(4);
                    cfgEv.put("type", "CONFIG_CHANGE");
                    cfgEv.put("frame", localFrames);
                    cfgEv.put("elapsedMs", elapsedMs);
                    cfgEv.put("changes", diffs);
                    enqueueLine(GSON.toJson(cfgEv));
                }
            }
        } catch (Throwable ignored) {}
        lastConfig = null;

        Map<String, Object> summaryMap = localSummary != null
                ? localSummary.buildSummary(localSessionId, localStartTs, elapsedMs, localDropped, overruns,
                        localEnv, finalSnap != null ? finalSnap.toMap() : null)
                : new LinkedHashMap<>();

        LinkedBlockingQueue<String> queue = writeQueue;
        WriterLoop writerLoop = activeWriter;
        writeQueue = null;
        activeWriter = null;
        if (queue != null && writerLoop != null) {
            String summaryJson = GSON_PRETTY.toJson(summaryMap);
            enqueueControlStop(queue, writerLoop, summaryJson, localFrames);
        }
    }

    public static void mark(String label) {
        if (!recording) {
            notifyPlayer(Component.literal("[Nucleus Profiler] Not currently recording.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        String clean = (label == null || label.isBlank()) ? "marker" : label.trim();
        long elapsedMs = Math.max(0L, System.currentTimeMillis() - sessionStartMs);
        ProfilerSummaryBuilder s = summary;
        if (s != null) {
            s.recordMarker(frameCounter, elapsedMs, clean);
        }
        Map<String, Object> ev = new LinkedHashMap<>(4);
        ev.put("type", "USER_MARK");
        ev.put("frame", frameCounter);
        ev.put("elapsedMs", elapsedMs);
        ev.put("label", clean);
        enqueueLine(GSON.toJson(ev));
        notifyPlayer(Component.literal("[Nucleus Profiler] Marker @ frame " + frameCounter + ": " + clean)
                .withStyle(ChatFormatting.GREEN));
    }

    public static String statusText() {
        if (!recording) {
            return "Idle (Ctrl+F9 or /nucleus profile start [seconds])";
        }
        long elapsedSec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
        String limit = maxDurationMs > 0 ? ("/" + (maxDurationMs / 1000L) + "s") : "";
        return String.format(Locale.ROOT, "Recording %ds%s | frames=%d | dropped=%d | gpuOverruns=%d",
                elapsedSec, limit, frameCounter, droppedLines, GPU_RING.overruns());
    }

    // ─── Frame & Tick Boundaries ──────────────────────────────────────────

    public static void onFrameStart() {
        // CraterProfiler.frame();
        // if (com.hbm_m.client.dev.Mk5ClientBench.ENABLED) com.hbm_m.client.dev.Mk5ClientBench.frame();
        if (!recording) return;
        long now = System.nanoTime();
        FRAME.reset();
        if (lastFrameStartNs != 0L) {
            FRAME.hasPrevFrame = true;
            FRAME.dtUs = Math.max(0L, (now - lastFrameStartNs) / 1000L);
        }
        if (lastFrameEndNs != 0L) {
            FRAME.outsideRenderUs = Math.max(0L, (now - lastFrameEndNs) / 1000L);
        }
        lastFrameStartNs = now;
        renderStartNs = now;
        inFrame = true;
        shadowPassStartNs = 0L;
        shadowFlushStartNs = 0L;

        FRAME.gpuResolved = GPU_RING.pollAndBeginFrame(frameCounter, summary);
        if (RenderSystem.isOnRenderThread()) {
            GPU_RING.beginScope(GpuScope.GPU_FRAME_TOTAL);
        }

        if (frameCounter > 0 && (frameCounter % CONFIG_POLL_INTERVAL_FRAMES) == 0 && lastConfig != null) {
            try {
                RenderConfigSnapshot cur = RenderConfigSnapshot.capture();
                List<Map<String, Object>> diffs = cur.diffAgainst(lastConfig);
                if (!diffs.isEmpty()) {
                    long elapsedMs = Math.max(0L, System.currentTimeMillis() - sessionStartMs);
                    if (summary != null) {
                        summary.recordConfigChange(frameCounter, elapsedMs, diffs);
                    }
                    Map<String, Object> cfgEv = new LinkedHashMap<>(4);
                    cfgEv.put("type", "CONFIG_CHANGE");
                    cfgEv.put("frame", frameCounter);
                    cfgEv.put("elapsedMs", elapsedMs);
                    cfgEv.put("changes", diffs);
                    enqueueLine(GSON.toJson(cfgEv));
                }
                lastConfig = cur;
            } catch (Throwable ignored) {}
        }
    }

    public static void onFrameEnd() {
        if (!recording || !inFrame) return;
        inFrame = false;
        long now = System.nanoTime();
        FRAME.inRenderUs = Math.max(0L, (now - renderStartNs) / 1000L);
        lastFrameEndNs = now;

        if (RenderSystem.isOnRenderThread()) {
            GPU_RING.endScope(GpuScope.GPU_FRAME_TOTAL);
        }
        GPU_RING.endFrame();

        FRAME.clientTickUs = clientTickAccumNs / 1000L;
        FRAME.ticksRun = clientTicksAccum;
        clientTickAccumNs = 0L;
        clientTicksAccum = 0;

        long gcCountNow = 0L;
        long gcTimeNow = 0L;
        if (gcBeans != null) {
            for (int i = 0; i < gcBeans.size(); i++) {
                GarbageCollectorMXBean bean = gcBeans.get(i);
                long c = bean.getCollectionCount();
                long t = bean.getCollectionTime();
                if (c > 0L) gcCountNow += c;
                if (t > 0L) gcTimeNow += t;
            }
        }
        long gcCountDelta = Math.max(0L, gcCountNow - prevGcCount);
        long gcTimeMsDelta = Math.max(0L, gcTimeNow - prevGcTimeMs);
        prevGcCount = gcCountNow;
        prevGcTimeMs = gcTimeNow;

        long rollingMedianDtUs = computeRollingMedianDtUs();
        if (FRAME.hasPrevFrame) {
            recordRollingDt(FRAME.dtUs);
        }

        ProfilerSummaryBuilder localSummary = summary;
        Map<String, Object> timings = FRAME.buildTimingsMap(localSummary);
        boolean glDebugSync = lastConfig != null && lastConfig.isGlDebugSyncActive();
        List<String> causes = FRAME.classifyCauses(rollingMedianDtUs, glDebugSync, gcCountDelta, gcTimeMsDelta);
        boolean isSpike = FRAME.hasPrevFrame
                && (FRAME.dtUs > 16_667L || (rollingMedianDtUs > 1000L && FRAME.dtUs > (long) (rollingMedianDtUs * 1.8)));
        if (localSummary != null) {
            localSummary.recordFrameMeta(FRAME.dtUs, FRAME.hasPrevFrame, isSpike, causes);
            for (int i = 0; i < FRAME.meshes.size(); i++) {
                ProfilerFrameState.MeshHotspot m = FRAME.meshes.get(i);
                localSummary.recordMesh(m.pass, m.tag, m.inst, m.vis, m.rebakeReason, m.uploadBytes, m.dirtyCount, m.cpuUs);
            }
            if (FRAME.mdiCullTotalIn >= 0) {
                localSummary.recordMdiCull(FRAME.mdiCullTotalIn, FRAME.mdiCullTotalOut);
            }
        }

        long elapsedMs = Math.max(0L, System.currentTimeMillis() - sessionStartMs);
        Map<String, Object> frameObj = new LinkedHashMap<>(14);
        frameObj.put("type", "FRAME");
        frameObj.put("frame", frameCounter);
        frameObj.put("elapsedMs", elapsedMs);
        frameObj.put("timings", timings);
        frameObj.put("presence", FRAME.buildPresenceMap());
        frameObj.put("shadow", FRAME.buildShadowMap());
        if (!FRAME.bakeMain.isEmpty()) {
            frameObj.put("bakeMain", FRAME.bakeMain.toMap());
        }
        if (!FRAME.bakeShadow.isEmpty()) {
            frameObj.put("bakeShadow", FRAME.bakeShadow.toMap());
        }
        if (FRAME.companionBatches > 0 || FRAME.companionDraws > 0 || FRAME.companionDistCulled > 0) {
            Map<String, Object> comp = new LinkedHashMap<>(3);
            comp.put("batches", FRAME.companionBatches);
            comp.put("draws", FRAME.companionDraws);
            comp.put("distCulled", FRAME.companionDistCulled);
            frameObj.put("companion", comp);
        }
        Map<String, Object> mdiCullMap = FRAME.buildMdiCullMap();
        if (mdiCullMap != null) {
            frameObj.put("mdiCull", mdiCullMap);
        }
        if (FRAME.gpuResolved != null && !FRAME.gpuResolved.isEmpty()) {
            frameObj.put("gpu", FRAME.gpuResolved);
        }
        if (!causes.isEmpty()) {
            frameObj.put("causes", causes);
        }
        if (gcCountDelta > 0L) {
            Map<String, Object> gc = new LinkedHashMap<>(2);
            gc.put("countDelta", gcCountDelta);
            gc.put("timeMsDelta", gcTimeMsDelta);
            frameObj.put("gc", gc);
        }
        List<Map<String, Object>> topMeshes = FRAME.topMeshesList(10);
        if (topMeshes != null) {
            frameObj.put("topMeshes", topMeshes);
        }

        enqueueLine(GSON.toJson(frameObj));
        frameCounter++;

        if (maxDurationMs > 0L && elapsedMs >= maxDurationMs) {
            stop();
        }
    }

    public static void onClientTickStart() {
        if (!recording) return;
        clientTickStartNs = System.nanoTime();
    }

    public static void onClientTickEnd() {
        if (!recording || clientTickStartNs == 0L) return;
        long dt = Math.max(0L, System.nanoTime() - clientTickStartNs);
        clientTickStartNs = 0L;
        clientTickAccumNs += dt;
        clientTicksAccum++;
    }

    // ─── GPU Scopes ───────────────────────────────────────────────────────

    public static void beginGpuScope(GpuScope scope) {
        if (!recording) return;
        GPU_RING.beginScope(scope);
    }

    public static void endGpuScope(GpuScope scope) {
        if (!recording) return;
        GPU_RING.endScope(scope);
    }

    // ─── CPU Phase Timings ────────────────────────────────────────────────

    public static void onShadowPassStart() {
        if (!recording) return;
        shadowPassStartNs = System.nanoTime();
    }

    public static void onShadowFlushStart() {
        if (!recording) return;
        long now = System.nanoTime();
        shadowFlushStartNs = now;
        if (shadowPassStartNs != 0L) {
            FRAME.shadowCollectUs += Math.max(0L, (now - shadowPassStartNs) / 1000L);
        }
    }

    public static void onShadowFlushEnd() {
        if (!recording || shadowFlushStartNs == 0L) return;
        FRAME.shadowFlushTotalUs += Math.max(0L, (System.nanoTime() - shadowFlushStartNs) / 1000L);
        shadowFlushStartNs = 0L;
    }

    public static void onShadowPassEnd() {
        if (!recording || shadowPassStartNs == 0L) return;
        FRAME.shadowTotalUs += Math.max(0L, (System.nanoTime() - shadowPassStartNs) / 1000L);
        shadowPassStartNs = 0L;
    }

    public static void recordShadowBakeTotalUs(long us) {
        if (!recording) return;
        FRAME.shadowBakeTotalUs += Math.max(0L, us);
    }

    public static void recordShadowTier2Us(long us) {
        if (!recording) return;
        FRAME.shadowTier2Us += Math.max(0L, us);
    }

    public static void recordShadowTier3Us(long us) {
        if (!recording) return;
        FRAME.shadowTier3Us += Math.max(0L, us);
    }

    public static void recordMainAfterSkyUs(long us) {
        if (!recording) return;
        FRAME.mainAfterSkyUs += Math.max(0L, us);
    }

    public static void recordMainBeforeBeUs(long us) {
        if (!recording) return;
        FRAME.mainBeforeBeUs += Math.max(0L, us);
    }

    public static void recordMainLightDrainUs(long us) {
        if (!recording) return;
        FRAME.mainLightDrainUs += Math.max(0L, us);
    }

    public static void recordMainRigDrainUs(long us) {
        if (!recording) return;
        FRAME.mainRigDrainUs += Math.max(0L, us);
    }

    public static void recordMainCollectUs(long us) {
        if (!recording) return;
        FRAME.mainCollectUs += Math.max(0L, us);
    }

    public static void recordMainPresentTotalUs(long us) {
        if (!recording) return;
        FRAME.mainPresentTotalUs += Math.max(0L, us);
    }

    public static void recordMainInstancedFlushUs(long us) {
        if (!recording) return;
        FRAME.mainInstancedFlushUs += Math.max(0L, us);
    }

    public static void recordMainBakeTotalUs(long us) {
        if (!recording) return;
        FRAME.mainBakeTotalUs += Math.max(0L, us);
    }

    public static void recordMainBakeHiZCpuUs(long us) {
        if (!recording) return;
        FRAME.mainBakeHiZCpuUs += Math.max(0L, us);
    }

    public static void recordMainMdiUs(long us) {
        if (!recording) return;
        FRAME.mainMdiUs += Math.max(0L, us);
    }

    public static void recordMainFadingUs(long us) {
        if (!recording) return;
        FRAME.mainFadingUs += Math.max(0L, us);
    }

    public static void recordMainDeferredFluidsUs(long us) {
        if (!recording) return;
        FRAME.mainDeferredFluidsUs += Math.max(0L, us);
    }

    public static void recordMainAfterLevelUs(long us) {
        if (!recording) return;
        FRAME.mainAfterLevelUs += Math.max(0L, us);
    }

    public static void recordPostCompositeUs(long us) {
        if (!recording) return;
        FRAME.postCompositeUs += Math.max(0L, us);
    }

    // ─── Bake Pass Stats ──────────────────────────────────────────────────

    private static ProfilerFrameState.BakePassStats bakeStats(int mode) {
        return mode == NucleusGpuBaker.MODE_SHADOW ? FRAME.bakeShadow : FRAME.bakeMain;
    }

    public static void recordBakeEntry(int mode) {
        if (!recording) return;
        bakeStats(mode).entries++;
    }

    public static void recordBakeEpochSkip(int mode) {
        if (!recording) return;
        bakeStats(mode).epochSkips++;
    }

    public static void recordBakeDiff(int mode, int count, int stride, boolean trackedJointForced, long us) {
        if (!recording) return;
        ProfilerFrameState.BakePassStats s = bakeStats(mode);
        s.diffRuns++;
        s.diffFloatsScanned += (long) count * stride;
        if (trackedJointForced) {
            s.trackedJointForcedDiffs++;
        }
        long clamped = Math.max(0L, us);
        if (mode == NucleusGpuBaker.MODE_SHADOW) {
            FRAME.shadowBakeDiffUs += clamped;
        } else {
            FRAME.mainBakeDiffUs += clamped;
        }
    }

    public static void recordBakeRebake(int mode, String reason, int count, int dirtyCount) {
        if (!recording) return;
        ProfilerFrameState.BakePassStats s = bakeStats(mode);
        if (reason != null && reason.startsWith("DIRTY")) {
            s.dirtyRebakes++;
            s.dirtyInstExpanded += dirtyCount;
        } else {
            s.fullRebakes++;
            s.fullInstExpanded += count;
            if ("FULL_FIRST_ALLOC".equals(reason)) {
                s.fullRebakeFirstAlloc++;
            } else if ("FULL_COUNT_MISMATCH".equals(reason)) {
                s.fullRebakeCountMismatch++;
            } else {
                s.fullRebakeOther++;
            }
        }
    }

    public static void recordBakeUpload(int mode, long bytes, long us) {
        if (!recording) return;
        bakeStats(mode).uploadBytes += Math.max(0L, bytes);
        long clamped = Math.max(0L, us);
        if (mode == NucleusGpuBaker.MODE_SHADOW) {
            FRAME.shadowBakeUploadUs += clamped;
        } else {
            FRAME.mainBakeUploadUs += clamped;
        }
    }

    public static void recordBakeExpandCpu(int mode, long us) {
        if (!recording) return;
        long clamped = Math.max(0L, us);
        if (mode == NucleusGpuBaker.MODE_SHADOW) {
            FRAME.shadowBakeExpandCpuUs += clamped;
        } else {
            FRAME.mainBakeExpandCpuUs += clamped;
        }
    }

    public static void recordBakeCullRun(int mode, long us) {
        if (!recording) return;
        bakeStats(mode).cullRuns++;
        long clamped = Math.max(0L, us);
        if (mode == NucleusGpuBaker.MODE_SHADOW) {
            FRAME.shadowBakeCullCpuUs += clamped;
        } else {
            FRAME.mainBakeCullCpuUs += clamped;
        }
    }

    public static void recordBakeCullSkip(int mode) {
        if (!recording) return;
        bakeStats(mode).cullSkipped++;
    }

    public static void recordBakeReadback(int mode, long us) {
        if (!recording) return;
        bakeStats(mode).syncReadbacks++;
        long clamped = Math.max(0L, us);
        if (mode == NucleusGpuBaker.MODE_SHADOW) {
            FRAME.shadowBakeReadbackUs += clamped;
        } else {
            FRAME.mainBakeReadbackUs += clamped;
        }
    }

    public static void recordBakeMultiDrawCpu(int mode, long us) {
        if (!recording) return;
        long clamped = Math.max(0L, us);
        if (mode == NucleusGpuBaker.MODE_SHADOW) {
            FRAME.shadowMultiDrawCpuUs += clamped;
        } else {
            FRAME.mainMultiDrawCpuUs += clamped;
        }
    }

    public static void recordBakeMdicUsed(int mode) {
        if (!recording) return;
        bakeStats(mode).mdicUsed++;
    }

    public static void recordBakeFailedEntry(int mode) {
        if (!recording) return;
        bakeStats(mode).bakeFailedEntries++;
    }

    public static void recordBakeFlushInst(int mode, int total, long vis, long occl) {
        if (!recording) return;
        ProfilerFrameState.BakePassStats s = bakeStats(mode);
        s.totalInst += total;
        if (vis < 0L) {
            s.visInst = -1;
        } else if (s.visInst >= 0) {
            s.visInst += (int) vis;
        }
        if (occl < 0L) {
            s.occlInst = -1;
        } else if (s.occlInst >= 0) {
            s.occlInst += (int) occl;
        }
    }

    public static void recordMeshHotspot(String pass, String tag, int inst, int vis,
                                         String rebakeReason, long uploadBytes, int dirtyCount, long cpuUs) {
        if (!recording) return;
        FRAME.meshes.add(new ProfilerFrameState.MeshHotspot(
                pass, tag != null ? tag : "unknown", inst, vis,
                rebakeReason != null ? rebakeReason : "NONE",
                uploadBytes, dirtyCount, Math.max(0L, cpuUs)));
    }

    public static void recordPoolRealloc(int mode) {
        if (!recording) return;
        bakeStats(mode).poolReallocs++;
    }

    public static void recordPoolRelayout(int mode) {
        if (!recording) return;
        bakeStats(mode).poolRelayouts++;
    }

    public static void recordLruEviction(int mode) {
        if (!recording) return;
        bakeStats(mode).lruEvictions++;
    }

    // ─── Presence / Collect / MachineBer / Instancer Counters ─────────────

    public static void recordBypassPresence(int trackedBEs, int chunkBuckets) {
        if (!recording) return;
        FRAME.trackedBEs = trackedBEs;
        FRAME.chunkBuckets = chunkBuckets;
    }

    public static void recordBucketVisited() {
        if (!recording) return;
        FRAME.bucketsVisited++;
    }

    public static void recordBucketDistCulled() {
        if (!recording) return;
        FRAME.bucketsDistCulled++;
    }

    public static void recordBucketFrustumCulled() {
        if (!recording) return;
        FRAME.bucketsFrustumCulled++;
    }

    public static void recordBeVisited() {
        if (!recording) return;
        FRAME.beVisited++;
    }

    public static void recordBeDistCulled() {
        if (!recording) return;
        FRAME.beDistCulled++;
    }

    public static void recordFastAssertHit() {
        if (!recording) return;
        FRAME.fastAssertHits++;
    }

    public static void recordFrozenRosterHit() {
        if (!recording) return;
        FRAME.frozenRosterHits++;
    }

    public static void recordFastParametricHit() {
        if (!recording) return;
        FRAME.fastParametricHits++;
    }

    public static void recordPartialAssert() {
        if (!recording) return;
        FRAME.partialAsserts++;
    }

    public static void recordFullCollect() {
        if (!recording) return;
        FRAME.fullCollects++;
    }

    public static void recordCapOverflowDrop() {
        if (!recording) return;
        FRAME.capOverflowDrops++;
    }

    public static void recordSlotHwm(int hwm) {
        if (!recording) return;
        if (hwm > FRAME.maxSlotHwm) {
            FRAME.maxSlotHwm = hwm;
        }
    }

    // ─── Shadow & Companion Counters ──────────────────────────────────────

    public static void recordShadowBerCall() {
        if (!recording) return;
        FRAME.shadowBerCalls++;
    }

    public static void recordPrebakeConsumed() {
        if (!recording) return;
        FRAME.prebakeConsumed++;
    }

    public static void recordPrebakeRejectedHooks() {
        if (!recording) return;
        FRAME.prebakeRejectedHooks++;
    }

    public static void recordPrebakeRejectedDynamic() {
        if (!recording) return;
        FRAME.prebakeRejectedDynamic++;
    }

    public static void recordPrebakeRejectedOther() {
        if (!recording) return;
        FRAME.prebakeRejectedOther++;
    }

    public static void recordShadowPrebakeDirectEntry() {
        if (!recording) return;
        FRAME.prebakeDirectEntries++;
    }

    public static void recordShadowCopyOnAppendEntry() {
        if (!recording) return;
        FRAME.copyOnAppendEntries++;
    }

    public static void recordShadowFallbackAppended() {
        if (!recording) return;
        FRAME.fallbackAppended++;
    }

    public static void recordShadowFlushSummary(String tier, int entries, int instances) {
        if (!recording) return;
        FRAME.shadowFlushTier = tier != null ? tier : "";
        FRAME.shadowEntries = entries;
        FRAME.shadowInstances = instances;
    }

    public static void recordCompanionBatch() {
        if (!recording) return;
        FRAME.companionBatches++;
    }

    public static void recordCompanionDraw() {
        if (!recording) return;
        FRAME.companionDraws++;
    }

    public static void recordCompanionDistCulled() {
        if (!recording) return;
        FRAME.companionDistCulled++;
    }

    public static void recordMdiCullStats(int cmds, int totalIn, int totalOut) {
        if (!recording) return;
        FRAME.mdiCullCmds = cmds;
        FRAME.mdiCullTotalIn = totalIn;
        FRAME.mdiCullTotalOut = totalOut;
    }

    // ─── Internal Helpers ─────────────────────────────────────────────────

    private static void initGcBaseline() {
        gcBeans = ManagementFactory.getGarbageCollectorMXBeans();
        long c = 0L;
        long t = 0L;
        if (gcBeans != null) {
            for (int i = 0; i < gcBeans.size(); i++) {
                long bc = gcBeans.get(i).getCollectionCount();
                long bt = gcBeans.get(i).getCollectionTime();
                if (bc > 0L) c += bc;
                if (bt > 0L) t += bt;
            }
        }
        prevGcCount = c;
        prevGcTimeMs = t;
    }

    private static long computeRollingMedianDtUs() {
        if (rollingDtCount < 5) return 0L;
        System.arraycopy(rollingDt, 0, rollingSortScratch, 0, rollingDtCount);
        Arrays.sort(rollingSortScratch, 0, rollingDtCount);
        return rollingSortScratch[rollingDtCount / 2];
    }

    private static void recordRollingDt(long dtUs) {
        rollingDt[rollingDtIdx] = dtUs;
        rollingDtIdx = (rollingDtIdx + 1) % ROLLING_DT_WINDOW;
        if (rollingDtCount < ROLLING_DT_WINDOW) {
            rollingDtCount++;
        }
    }

    private static Map<String, Object> captureEnvironment() {
        Map<String, Object> env = new LinkedHashMap<>(10);
        try {
            env.put("mcVersion", Minecraft.getInstance().getLaunchedVersion());
        } catch (Throwable ignored) {}
        env.put("osName", System.getProperty("os.name", "unknown"));
        env.put("osArch", System.getProperty("os.arch", "unknown"));
        env.put("javaVersion", System.getProperty("java.version", "unknown"));
        env.put("cpuCores", Runtime.getRuntime().availableProcessors());
        env.put("maxHeapMB", Runtime.getRuntime().maxMemory() >> 20);
        if (RenderSystem.isOnRenderThread()) {
            try {
                env.put("gpuRenderer", GL11.glGetString(GL11.GL_RENDERER));
                env.put("glVersion", GL11.glGetString(GL11.GL_VERSION));
            } catch (Throwable ignored) {}
        }
        return env;
    }

    private static void enqueueLine(String jsonLine) {
        LinkedBlockingQueue<String> q = writeQueue;
        if (q == null) return;
        if (!q.offer(jsonLine)) {
            droppedLines++;
        }
    }

    private static void enqueueControlStop(LinkedBlockingQueue<String> q, WriterLoop writer,
                                           String summaryJson, long totalFrames) {
        writer.setStopPayload(summaryJson, totalFrames);
        while (!q.offer(STOP_SENTINEL)) {
            if (q.poll() != null) {
                droppedLines++;
            }
            // If poll() returned null, WriterLoop just drained the queue; retry offer().
        }
    }

    private static void notifyPlayer(Component msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.displayClientMessage(msg, false);
        }
    }

    private static final class WriterLoop implements Runnable {
        private final LinkedBlockingQueue<String> queue;
        private final File jsonlFile;
        private final File summaryFile;
        private volatile String stopSummaryJson;
        private volatile long stopTotalFrames;

        WriterLoop(LinkedBlockingQueue<String> queue, File jsonlFile, File summaryFile) {
            this.queue = queue;
            this.jsonlFile = jsonlFile;
            this.summaryFile = summaryFile;
        }

        void setStopPayload(String summaryJson, long totalFrames) {
            this.stopSummaryJson = summaryJson;
            this.stopTotalFrames = totalFrames;
        }

        @Override
        public void run() {
            try (BufferedWriter bw = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(jsonlFile), StandardCharsets.UTF_8), 65536)) {
                int sinceFlush = 0;
                while (true) {
                    String item = queue.take();
                    if (item == STOP_SENTINEL) {
                        break;
                    }
                    bw.write(item);
                    bw.newLine();
                    if (++sinceFlush >= 64) {
                        bw.flush();
                        sinceFlush = 0;
                    }
                }
                bw.flush();
            } catch (Throwable t) {
                MainRegistry.LOGGER.error("[Nucleus Profiler] JSONL writer failed", t);
            }

            String summaryJson = this.stopSummaryJson;
            long totalFrames = this.stopTotalFrames;
            if (summaryJson != null) {
                try (BufferedWriter sw = new BufferedWriter(
                        new OutputStreamWriter(new FileOutputStream(summaryFile), StandardCharsets.UTF_8), 32768)) {
                    sw.write(summaryJson);
                    sw.flush();
                } catch (Throwable t) {
                    MainRegistry.LOGGER.error("[Nucleus Profiler] Failed to write summary JSON", t);
                }
            }

            MainRegistry.LOGGER.info("[Nucleus Profiler] Profile saved: {} and {} ({} frames)",
                    summaryFile.getAbsolutePath(), jsonlFile.getAbsolutePath(), totalFrames);

            final long finalFrames = totalFrames;
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    Component summaryLink = Component.literal(summaryFile.getName()).withStyle(Style.EMPTY
                            .withColor(ChatFormatting.UNDERLINE)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, summaryFile.getAbsolutePath())));
                    Component jsonlLink = Component.literal(jsonlFile.getName()).withStyle(Style.EMPTY
                            .withColor(ChatFormatting.UNDERLINE)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, jsonlFile.getAbsolutePath())));
                    notifyPlayer(Component.literal("[Nucleus Profiler] Stopped (" + finalFrames + " frames): ")
                            .withStyle(ChatFormatting.GREEN)
                            .append(summaryLink)
                            .append(Component.literal(" | ").withStyle(ChatFormatting.GRAY))
                            .append(jsonlLink));
                });
            }
        }
    }
}

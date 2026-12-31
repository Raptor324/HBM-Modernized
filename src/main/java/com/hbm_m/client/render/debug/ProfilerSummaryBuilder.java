package com.hbm_m.client.render.debug;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Streaming session aggregator for {@link NucleusRenderProfiler}.
 * Tracks per-phase latency distributions, GPU scope timings, root-cause frequencies,
 * and per-mesh hotspots to emit {@code profile_<ts>_summary.json} on stop.
 */
@OnlyIn(Dist.CLIENT)
final class ProfilerSummaryBuilder {

    private static final int MAX_SAMPLES = 36_000;

    static final class PhaseAccum {
        final String name;
        long count;
        long sumUs;
        long maxUs;
        long[] samples = new long[256];
        int sampleLen;

        PhaseAccum(String name) {
            this.name = name;
        }

        void add(long us) {
            if (us < 0L) us = 0L;
            count++;
            sumUs += us;
            if (us > maxUs) maxUs = us;
            if (sampleLen < MAX_SAMPLES) {
                if (sampleLen == samples.length) {
                    samples = Arrays.copyOf(samples, Math.min(MAX_SAMPLES, samples.length * 2));
                }
                samples[sampleLen++] = us;
            }
        }

        Map<String, Object> summarize(long totalFrameUs) {
            Map<String, Object> m = new LinkedHashMap<>(8);
            m.put("samples", count);
            m.put("avgUs", count > 0 ? Math.round((double) sumUs / count) : 0L);
            if (sampleLen > 0) {
                long[] sorted = Arrays.copyOf(samples, sampleLen);
                Arrays.sort(sorted);
                m.put("p50Us", percentile(sorted, 0.50));
                m.put("p95Us", percentile(sorted, 0.95));
                m.put("p99Us", percentile(sorted, 0.99));
            }
            m.put("maxUs", maxUs);
            m.put("totalMs", round2(sumUs / 1000.0));
            if (totalFrameUs > 0L) {
                m.put("pctOfFrame", round2(100.0 * sumUs / totalFrameUs));
            }
            return m;
        }
    }

    static final class CauseAccum {
        final String cause;
        int frames;
        long totalDtUs;
        long maxDtUs;

        CauseAccum(String cause) {
            this.cause = cause;
        }
    }

    static final class MeshAccum {
        final String key;
        final String pass;
        final String tag;
        int calls;
        long sumInst;
        int maxInst;
        long sumVis;
        int visCalls;
        long sumCpuUs;
        long maxCpuUs;
        long totalUploadBytes;
        int fullRebakes;
        int dirtyRebakes;
        final Map<String, Integer> reasons = new LinkedHashMap<>();

        MeshAccum(String key, String pass, String tag) {
            this.key = key;
            this.pass = pass;
            this.tag = tag;
        }
    }

    private final Map<String, PhaseAccum> cpuPhases = new LinkedHashMap<>();
    private final Map<String, PhaseAccum> gpuScopes = new LinkedHashMap<>();
    private final Map<String, CauseAccum> causes = new LinkedHashMap<>();
    private final Map<String, MeshAccum> meshes = new LinkedHashMap<>();
    private final List<Map<String, Object>> configChanges = new ArrayList<>();
    private final List<Map<String, Object>> markers = new ArrayList<>();

    private long totalFrames;
    private long spikeFrames;
    private long totalDtUs;

    private long mdiCullSamples;
    private long mdiCullSumTotalInst;
    private long mdiCullSumVisInst;
    private double mdiCullSumCulledPct;

    void recordCpuPhase(String name, long us) {
        cpuPhases.computeIfAbsent(name, PhaseAccum::new).add(us);
    }

    void recordGpuScope(String name, long us) {
        gpuScopes.computeIfAbsent(name, PhaseAccum::new).add(us);
    }

    void recordFrameMeta(long dtUs, boolean hasDt, boolean spike, List<String> frameCauses) {
        totalFrames++;
        if (hasDt) {
            totalDtUs += Math.max(0L, dtUs);
        }
        if (spike) spikeFrames++;
        if (frameCauses != null) {
            for (String c : frameCauses) {
                CauseAccum acc = causes.computeIfAbsent(c, CauseAccum::new);
                acc.frames++;
                acc.totalDtUs += Math.max(0L, dtUs);
                if (dtUs > acc.maxDtUs) acc.maxDtUs = dtUs;
            }
        }
    }

    void recordMesh(String pass, String tag, int inst, int vis, String rebakeReason,
                    long uploadBytes, int dirtyCount, long cpuUs) {
        String key = pass + ":" + tag;
        MeshAccum m = meshes.computeIfAbsent(key, k -> new MeshAccum(k, pass, tag));
        m.calls++;
        m.sumInst += inst;
        if (inst > m.maxInst) m.maxInst = inst;
        if (vis >= 0) {
            m.sumVis += vis;
            m.visCalls++;
        }
        m.sumCpuUs += Math.max(0L, cpuUs);
        if (cpuUs > m.maxCpuUs) m.maxCpuUs = cpuUs;
        m.totalUploadBytes += Math.max(0L, uploadBytes);
        if (rebakeReason != null && !rebakeReason.isEmpty() && !"NONE".equals(rebakeReason)) {
            if (rebakeReason.startsWith("FULL")) m.fullRebakes++;
            else if (rebakeReason.startsWith("DIRTY")) m.dirtyRebakes++;
            m.reasons.merge(rebakeReason, 1, Integer::sum);
        }
    }

    void recordConfigChange(long frame, long elapsedMs, List<Map<String, Object>> diffs) {
        Map<String, Object> entry = new LinkedHashMap<>(3);
        entry.put("frame", frame);
        entry.put("elapsedMs", elapsedMs);
        entry.put("changes", diffs);
        configChanges.add(entry);
    }

    void recordMarker(long frame, long elapsedMs, String label) {
        Map<String, Object> entry = new LinkedHashMap<>(3);
        entry.put("frame", frame);
        entry.put("elapsedMs", elapsedMs);
        entry.put("label", label);
        markers.add(entry);
    }

    void recordMdiCull(int totalIn, int totalOut) {
        if (totalIn < 0) {
            return;
        }
        mdiCullSamples++;
        mdiCullSumTotalInst += totalIn;
        mdiCullSumVisInst += Math.max(0, totalOut);
        int culled = Math.max(0, totalIn - totalOut);
        mdiCullSumCulledPct += totalIn > 0 ? (100.0 * culled / totalIn) : 0.0;
    }

    Map<String, Object> buildSummary(String sessionId, String startTs, long elapsedMs,
                                     long droppedLines, long gpuRingOverruns,
                                     Map<String, Object> sessionEnv,
                                     Map<String, Object> finalRenderConfig) {
        Map<String, Object> out = new LinkedHashMap<>(16);
        out.put("sessionId", sessionId);
        out.put("startedAt", startTs);
        out.put("elapsedMs", elapsedMs);
        out.put("totalFrames", totalFrames);
        out.put("spikeFrames", spikeFrames);
        out.put("droppedJsonlLines", droppedLines);
        out.put("gpuRingOverruns", gpuRingOverruns);

        PhaseAccum dt = cpuPhases.get("dtUs");
        Map<String, Object> fps = new LinkedHashMap<>(6);
        if (dt != null && dt.count > 0) {
            double avgUs = (double) dt.sumUs / dt.count;
            fps.put("avgFps", avgUs > 0 ? round2(1_000_000.0 / avgUs) : 0.0);
            Map<String, Object> dtStat = dt.summarize(0L);
            long p50 = ((Number) dtStat.getOrDefault("p50Us", 0L)).longValue();
            long p95 = ((Number) dtStat.getOrDefault("p95Us", 0L)).longValue();
            long p99 = ((Number) dtStat.getOrDefault("p99Us", 0L)).longValue();
            fps.put("p50Fps", p50 > 0 ? round2(1_000_000.0 / p50) : 0.0);
            fps.put("p95Fps", p95 > 0 ? round2(1_000_000.0 / p95) : 0.0);
            fps.put("p99Fps", p99 > 0 ? round2(1_000_000.0 / p99) : 0.0);
            fps.put("dtUs", dtStat);
        }
        out.put("fpsOverview", fps);

        // Ranked root causes
        List<CauseAccum> causeList = new ArrayList<>(causes.values());
        causeList.sort(Comparator.comparingInt((CauseAccum c) -> c.frames)
                .thenComparingLong((CauseAccum c) -> c.totalDtUs)
                .reversed());
        List<Map<String, Object>> rankedCauses = new ArrayList<>(causeList.size());
        for (CauseAccum c : causeList) {
            Map<String, Object> cm = new LinkedHashMap<>(5);
            cm.put("cause", c.cause);
            cm.put("frames", c.frames);
            cm.put("pctFrames", totalFrames > 0 ? round2(100.0 * c.frames / totalFrames) : 0.0);
            cm.put("avgDtMs", c.frames > 0 ? round2((double) c.totalDtUs / c.frames / 1000.0) : 0.0);
            cm.put("maxDtMs", round2(c.maxDtUs / 1000.0));
            rankedCauses.add(cm);
        }
        out.put("rootCauseRanking", rankedCauses);

        // CPU phase breakdown
        Map<String, Object> cpuMap = new LinkedHashMap<>(cpuPhases.size());
        for (PhaseAccum p : cpuPhases.values()) {
            if (p.sumUs > 0L || "dtUs".equals(p.name) || "inRenderUs".equals(p.name) || "outsideRenderUs".equals(p.name)) {
                cpuMap.put(p.name, p.summarize(totalDtUs));
            }
        }
        out.put("cpuPhases", cpuMap);

        // GPU scope breakdown
        Map<String, Object> gpuMap = new LinkedHashMap<>(gpuScopes.size());
        for (PhaseAccum p : gpuScopes.values()) {
            if (p.count > 0L) {
                gpuMap.put(p.name, p.summarize(totalDtUs));
            }
        }
        out.put("gpuScopes", gpuMap);

        // Top 20 heaviest meshes
        List<MeshAccum> meshList = new ArrayList<>(meshes.values());
        meshList.sort(Comparator.comparingLong((MeshAccum m) -> m.sumCpuUs)
                .thenComparingLong((MeshAccum m) -> m.totalUploadBytes)
                .reversed());
        List<Map<String, Object>> topMeshes = new ArrayList<>(Math.min(20, meshList.size()));
        for (int i = 0; i < Math.min(20, meshList.size()); i++) {
            MeshAccum m = meshList.get(i);
            Map<String, Object> mm = new LinkedHashMap<>(11);
            mm.put("pass", m.pass);
            mm.put("tag", m.tag);
            mm.put("calls", m.calls);
            mm.put("avgInst", m.calls > 0 ? m.sumInst / m.calls : 0L);
            mm.put("maxInst", m.maxInst);
            mm.put("avgVis", m.visCalls > 0 ? m.sumVis / m.visCalls : -1L);
            mm.put("totalCpuMs", round2(m.sumCpuUs / 1000.0));
            mm.put("maxCpuUs", m.maxCpuUs);
            mm.put("totalUploadMB", round2(m.totalUploadBytes / (1024.0 * 1024.0)));
            mm.put("fullRebakes", m.fullRebakes);
            mm.put("dirtyRebakes", m.dirtyRebakes);
            if (!m.reasons.isEmpty()) mm.put("reasons", m.reasons);
            topMeshes.add(mm);
        }
        out.put("topMeshes", topMeshes);

        if (mdiCullSamples > 0L) {
            Map<String, Object> mdiCull = new LinkedHashMap<>(4);
            mdiCull.put("samples", mdiCullSamples);
            mdiCull.put("avgTotalInst", round2((double) mdiCullSumTotalInst / mdiCullSamples));
            mdiCull.put("avgVisInst", round2((double) mdiCullSumVisInst / mdiCullSamples));
            mdiCull.put("avgCulledPct", round2(mdiCullSumCulledPct / mdiCullSamples));
            out.put("mdiCull", mdiCull);
        }

        out.put("configChanges", configChanges);
        out.put("markers", markers);
        out.put("environment", sessionEnv);
        out.put("finalRenderConfig", finalRenderConfig);
        return out;
    }

    private static long percentile(long[] sorted, double p) {
        int idx = (int) Math.min(sorted.length - 1, Math.max(0, Math.round(p * (sorted.length - 1))));
        return sorted[idx];
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}

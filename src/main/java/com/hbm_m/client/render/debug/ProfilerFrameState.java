package com.hbm_m.client.render.debug;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mutable per-frame accumulator for {@link NucleusRenderProfiler}.
 * Owned exclusively by the render thread during a frame; reset at {@code onFrameStart()}.
 */
@OnlyIn(Dist.CLIENT)
final class ProfilerFrameState {

    static final class BakePassStats {
        int entries;
        int epochSkips;
        int diffRuns;
        long diffFloatsScanned;
        int trackedJointForcedDiffs;
        int fullRebakes;
        int fullRebakeFirstAlloc;
        int fullRebakeCountMismatch;
        int fullRebakeOther;
        int dirtyRebakes;
        int dirtyInstExpanded;
        int fullInstExpanded;
        long uploadBytes;
        int cullRuns;
        int cullSkipped;
        int totalInst;
        int visInst;
        int occlInst;
        int mdicUsed;
        int syncReadbacks;
        int bakeFailedEntries;
        int poolReallocs;
        int poolRelayouts;
        int lruEvictions;

        void reset() {
            entries = epochSkips = diffRuns = trackedJointForcedDiffs = 0;
            diffFloatsScanned = uploadBytes = 0L;
            fullRebakes = fullRebakeFirstAlloc = fullRebakeCountMismatch = fullRebakeOther = 0;
            dirtyRebakes = dirtyInstExpanded = fullInstExpanded = 0;
            cullRuns = cullSkipped = totalInst = visInst = occlInst = 0;
            mdicUsed = syncReadbacks = bakeFailedEntries = 0;
            poolReallocs = poolRelayouts = lruEvictions = 0;
        }

        boolean isEmpty() {
            return entries == 0 && diffRuns == 0 && cullRuns == 0 && poolReallocs == 0 && poolRelayouts == 0 && lruEvictions == 0;
        }

        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>(24);
            m.put("entries", entries);
            m.put("epochSkips", epochSkips);
            m.put("diffRuns", diffRuns);
            m.put("diffFloatsScanned", diffFloatsScanned);
            m.put("trackedJointForcedDiffs", trackedJointForcedDiffs);
            m.put("fullRebakes", fullRebakes);
            m.put("fullRebakeFirstAlloc", fullRebakeFirstAlloc);
            m.put("fullRebakeCountMismatch", fullRebakeCountMismatch);
            m.put("fullRebakeOther", fullRebakeOther);
            m.put("dirtyRebakes", dirtyRebakes);
            m.put("dirtyInstExpanded", dirtyInstExpanded);
            m.put("fullInstExpanded", fullInstExpanded);
            m.put("uploadBytes", uploadBytes);
            m.put("cullRuns", cullRuns);
            m.put("cullSkipped", cullSkipped);
            m.put("totalInst", totalInst);
            m.put("visInst", visInst);
            m.put("occlInst", occlInst);
            m.put("mdicUsed", mdicUsed);
            m.put("syncReadbacks", syncReadbacks);
            m.put("bakeFailedEntries", bakeFailedEntries);
            m.put("poolReallocs", poolReallocs);
            m.put("poolRelayouts", poolRelayouts);
            m.put("lruEvictions", lruEvictions);
            return m;
        }
    }

    static final class MeshHotspot {
        final String pass;
        final String tag;
        final int inst;
        final int vis;
        final String rebakeReason;
        final long uploadBytes;
        final int dirtyCount;
        final long cpuUs;

        MeshHotspot(String pass, String tag, int inst, int vis, String rebakeReason,
                    long uploadBytes, int dirtyCount, long cpuUs) {
            this.pass = pass;
            this.tag = tag;
            this.inst = inst;
            this.vis = vis;
            this.rebakeReason = rebakeReason;
            this.uploadBytes = uploadBytes;
            this.dirtyCount = dirtyCount;
            this.cpuUs = cpuUs;
        }

        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>(8);
            m.put("pass", pass);
            m.put("tag", tag);
            m.put("inst", inst);
            m.put("vis", vis);
            m.put("rebakeReason", rebakeReason);
            m.put("uploadBytes", uploadBytes);
            m.put("dirtyCount", dirtyCount);
            m.put("cpuUs", cpuUs);
            return m;
        }
    }

    // Wall-clock & CPU timings (microseconds)
    boolean hasPrevFrame;
    long dtUs, inRenderUs, outsideRenderUs, clientTickUs;
    int ticksRun;
    long shadowTotalUs, shadowCollectUs, shadowFlushTotalUs;
    long shadowBakeTotalUs, shadowBakeDiffUs, shadowBakeUploadUs, shadowBakeExpandCpuUs;
    long shadowBakeCullCpuUs, shadowBakeReadbackUs, shadowMultiDrawCpuUs, shadowTier2Us, shadowTier3Us;
    long mainAfterSkyUs, mainBeforeBeUs, mainLightDrainUs, mainRigDrainUs, mainCollectUs;
    long mainPresentTotalUs, mainInstancedFlushUs;
    long mainBakeTotalUs, mainBakeDiffUs, mainBakeUploadUs, mainBakeExpandCpuUs;
    long mainBakeCullCpuUs, mainBakeHiZCpuUs, mainBakeReadbackUs, mainMultiDrawCpuUs;
    long mainMdiUs, mainFadingUs, mainDeferredFluidsUs, mainAfterLevelUs, postCompositeUs, unaccountedRenderUs;

    // Presence / Collect
    int trackedBEs, chunkBuckets, bucketsVisited, bucketsDistCulled, bucketsFrustumCulled;
    int beVisited, beDistCulled;
    int fastAssertHits, frozenRosterHits, fastParametricHits, partialAsserts, fullCollects;
    int capOverflowDrops, maxSlotHwm;

    // Shadow
    int shadowBerCalls, prebakeConsumed, prebakeRejectedHooks, prebakeRejectedDynamic, prebakeRejectedOther;
    int prebakeDirectEntries, copyOnAppendEntries, fallbackAppended;
    int shadowEntries, shadowInstances;
    String shadowFlushTier = "";

    // Bake
    final BakePassStats bakeMain = new BakePassStats();
    final BakePassStats bakeShadow = new BakePassStats();

    // Tier 3 companion
    int companionBatches, companionDraws, companionDistCulled;

    // MDI GPU cull
    int mdiCullCmds;
    int mdiCullTotalIn = -1;
    int mdiCullTotalOut = -1;

    // Hotspots
    final List<MeshHotspot> meshes = new ArrayList<>(64);

    // GPU resolved from ring
    List<Map<String, Object>> gpuResolved;

    void reset() {
        hasPrevFrame = false;
        dtUs = inRenderUs = outsideRenderUs = 0L;
        // Note: clientTickUs & ticksRun are drained/reset at frame emit so ticks between frames attach to the next frame
        shadowTotalUs = shadowCollectUs = shadowFlushTotalUs = 0L;
        shadowBakeTotalUs = shadowBakeDiffUs = shadowBakeUploadUs = shadowBakeExpandCpuUs = 0L;
        shadowBakeCullCpuUs = shadowBakeReadbackUs = shadowMultiDrawCpuUs = shadowTier2Us = shadowTier3Us = 0L;
        mainAfterSkyUs = mainBeforeBeUs = mainLightDrainUs = mainRigDrainUs = mainCollectUs = 0L;
        mainPresentTotalUs = mainInstancedFlushUs = 0L;
        mainBakeTotalUs = mainBakeDiffUs = mainBakeUploadUs = mainBakeExpandCpuUs = 0L;
        mainBakeCullCpuUs = mainBakeHiZCpuUs = mainBakeReadbackUs = mainMultiDrawCpuUs = 0L;
        mainMdiUs = mainFadingUs = mainDeferredFluidsUs = mainAfterLevelUs = postCompositeUs = unaccountedRenderUs = 0L;

        trackedBEs = chunkBuckets = bucketsVisited = bucketsDistCulled = bucketsFrustumCulled = 0;
        beVisited = beDistCulled = 0;
        fastAssertHits = frozenRosterHits = fastParametricHits = partialAsserts = fullCollects = 0;
        capOverflowDrops = maxSlotHwm = 0;

        shadowBerCalls = prebakeConsumed = prebakeRejectedHooks = prebakeRejectedDynamic = prebakeRejectedOther = 0;
        prebakeDirectEntries = copyOnAppendEntries = fallbackAppended = 0;
        shadowEntries = shadowInstances = 0;
        shadowFlushTier = "";

        bakeMain.reset();
        bakeShadow.reset();

        companionBatches = companionDraws = companionDistCulled = 0;
        mdiCullCmds = 0;
        mdiCullTotalIn = -1;
        mdiCullTotalOut = -1;
        meshes.clear();
        gpuResolved = null;
    }

    Map<String, Object> buildTimingsMap(ProfilerSummaryBuilder summary) {
        long accounted = shadowTotalUs + mainAfterSkyUs + mainBeforeBeUs + mainCollectUs
                + mainPresentTotalUs + mainAfterLevelUs + postCompositeUs;
        unaccountedRenderUs = Math.max(0L, inRenderUs - accounted);

        Map<String, Object> t = new LinkedHashMap<>(36);
        if (hasPrevFrame) {
            addT(t, summary, "dtUs", dtUs, true);
        } else {
            t.put("dtUs", dtUs);
        }
        addT(t, summary, "inRenderUs", inRenderUs, true);
        if (hasPrevFrame) {
            addT(t, summary, "outsideRenderUs", outsideRenderUs, true);
        } else {
            t.put("outsideRenderUs", outsideRenderUs);
        }
        addT(t, summary, "clientTickUs", clientTickUs, clientTickUs > 0);
        if (ticksRun > 0) t.put("ticksRun", ticksRun);
        addT(t, summary, "shadowTotalUs", shadowTotalUs, shadowTotalUs > 0);
        addT(t, summary, "shadowCollectUs", shadowCollectUs, shadowCollectUs > 0);
        addT(t, summary, "shadowFlushTotalUs", shadowFlushTotalUs, shadowFlushTotalUs > 0);
        addT(t, summary, "shadowBakeTotalUs", shadowBakeTotalUs, shadowBakeTotalUs > 0);
        addT(t, summary, "shadowBakeDiffUs", shadowBakeDiffUs, shadowBakeDiffUs > 0);
        addT(t, summary, "shadowBakeUploadUs", shadowBakeUploadUs, shadowBakeUploadUs > 0);
        addT(t, summary, "shadowBakeExpandCpuUs", shadowBakeExpandCpuUs, shadowBakeExpandCpuUs > 0);
        addT(t, summary, "shadowBakeCullCpuUs", shadowBakeCullCpuUs, shadowBakeCullCpuUs > 0);
        addT(t, summary, "shadowBakeReadbackUs", shadowBakeReadbackUs, shadowBakeReadbackUs > 0);
        addT(t, summary, "shadowMultiDrawCpuUs", shadowMultiDrawCpuUs, shadowMultiDrawCpuUs > 0);
        addT(t, summary, "shadowTier2Us", shadowTier2Us, shadowTier2Us > 0);
        addT(t, summary, "shadowTier3Us", shadowTier3Us, shadowTier3Us > 0);
        addT(t, summary, "mainAfterSkyUs", mainAfterSkyUs, mainAfterSkyUs > 0);
        addT(t, summary, "mainBeforeBeUs", mainBeforeBeUs, mainBeforeBeUs > 0);
        addT(t, summary, "mainLightDrainUs", mainLightDrainUs, mainLightDrainUs > 0);
        addT(t, summary, "mainRigDrainUs", mainRigDrainUs, mainRigDrainUs > 0);
        addT(t, summary, "mainCollectUs", mainCollectUs, mainCollectUs > 0);
        addT(t, summary, "mainPresentTotalUs", mainPresentTotalUs, mainPresentTotalUs > 0);
        addT(t, summary, "mainInstancedFlushUs", mainInstancedFlushUs, mainInstancedFlushUs > 0);
        addT(t, summary, "mainBakeTotalUs", mainBakeTotalUs, mainBakeTotalUs > 0);
        addT(t, summary, "mainBakeDiffUs", mainBakeDiffUs, mainBakeDiffUs > 0);
        addT(t, summary, "mainBakeUploadUs", mainBakeUploadUs, mainBakeUploadUs > 0);
        addT(t, summary, "mainBakeExpandCpuUs", mainBakeExpandCpuUs, mainBakeExpandCpuUs > 0);
        addT(t, summary, "mainBakeCullCpuUs", mainBakeCullCpuUs, mainBakeCullCpuUs > 0);
        addT(t, summary, "mainBakeHiZCpuUs", mainBakeHiZCpuUs, mainBakeHiZCpuUs > 0);
        addT(t, summary, "mainBakeReadbackUs", mainBakeReadbackUs, mainBakeReadbackUs > 0);
        addT(t, summary, "mainMultiDrawCpuUs", mainMultiDrawCpuUs, mainMultiDrawCpuUs > 0);
        addT(t, summary, "mainMdiUs", mainMdiUs, mainMdiUs > 0);
        addT(t, summary, "mainFadingUs", mainFadingUs, mainFadingUs > 0);
        addT(t, summary, "mainDeferredFluidsUs", mainDeferredFluidsUs, mainDeferredFluidsUs > 0);
        addT(t, summary, "mainAfterLevelUs", mainAfterLevelUs, mainAfterLevelUs > 0);
        addT(t, summary, "postCompositeUs", postCompositeUs, postCompositeUs > 0);
        addT(t, summary, "unaccountedRenderUs", unaccountedRenderUs, true);
        return t;
    }

    private static void addT(Map<String, Object> t, ProfilerSummaryBuilder summary,
                             String key, long us, boolean include) {
        if (summary != null) summary.recordCpuPhase(key, us);
        if (include) t.put(key, us);
    }

    Map<String, Object> buildPresenceMap() {
        Map<String, Object> m = new LinkedHashMap<>(14);
        m.put("trackedBEs", trackedBEs);
        m.put("chunkBuckets", chunkBuckets);
        m.put("bucketsVisited", bucketsVisited);
        m.put("bucketsDistCulled", bucketsDistCulled);
        m.put("bucketsFrustumCulled", bucketsFrustumCulled);
        m.put("beVisited", beVisited);
        m.put("beDistCulled", beDistCulled);
        m.put("fastAssertHits", fastAssertHits);
        m.put("frozenRosterHits", frozenRosterHits);
        m.put("fastParametricHits", fastParametricHits);
        m.put("partialAsserts", partialAsserts);
        m.put("fullCollects", fullCollects);
        m.put("capOverflowDrops", capOverflowDrops);
        m.put("maxSlotHwm", maxSlotHwm);
        return m;
    }

    Map<String, Object> buildShadowMap() {
        Map<String, Object> m = new LinkedHashMap<>(12);
        m.put("shadowBerCalls", shadowBerCalls);
        m.put("prebakeConsumed", prebakeConsumed);
        m.put("prebakeRejectedHooks", prebakeRejectedHooks);
        m.put("prebakeRejectedDynamic", prebakeRejectedDynamic);
        m.put("prebakeRejectedOther", prebakeRejectedOther);
        m.put("prebakeDirectEntries", prebakeDirectEntries);
        m.put("copyOnAppendEntries", copyOnAppendEntries);
        m.put("fallbackAppended", fallbackAppended);
        m.put("shadowEntries", shadowEntries);
        m.put("shadowInstances", shadowInstances);
        if (!shadowFlushTier.isEmpty()) m.put("shadowFlushTier", shadowFlushTier);
        return m;
    }

    Map<String, Object> buildMdiCullMap() {
        if (mdiCullTotalIn < 0) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>(4);
        m.put("cmds", mdiCullCmds);
        m.put("totalInst", mdiCullTotalIn);
        m.put("visInst", mdiCullTotalOut);
        int culled = Math.max(0, mdiCullTotalIn - mdiCullTotalOut);
        double culledPct = mdiCullTotalIn > 0
                ? Math.round((culled * 10000.0) / mdiCullTotalIn) / 100.0
                : 0.0;
        m.put("culledPct", culledPct);
        return m;
    }

    List<String> classifyCauses(long rollingMedianDtUs, boolean glDebugSync, long gcCountDelta, long gcTimeMsDelta) {
        boolean slow = dtUs > 16_667L || (rollingMedianDtUs > 1000L && dtUs > (long) (rollingMedianDtUs * 1.8));
        List<String> causes = new ArrayList<>(6);
        if (bakeShadow.fullRebakeCountMismatch > 0 || bakeMain.fullRebakeCountMismatch > 0) {
            causes.add("SHADOW_MAIN_COUNT_PINGPONG");
        }
        if (copyOnAppendEntries > 0) {
            causes.add("SHADOW_PREBAKE_COPY_ON_APPEND_DUPLICATION");
        }
        if (glDebugSync && slow) {
            causes.add("GL_DEBUG_SYNCHRONOUS_ACTIVE");
        }
        if (capOverflowDrops > 0) {
            causes.add("INSTANCE_CAP_OVERFLOW_SLOWPATH");
        }
        if (bakeMain.syncReadbacks > 0 || bakeShadow.syncReadbacks > 0) {
            causes.add("BAKE_SYNC_COUNT_READBACK");
        }
        if (bakeMain.poolRelayouts > 0 || bakeShadow.poolRelayouts > 0
                || bakeMain.poolReallocs > 0 || bakeShadow.poolReallocs > 0) {
            causes.add("POOL_RELAYOUT_CASCADE");
        }
        if (bakeMain.trackedJointForcedDiffs > 0 || bakeShadow.trackedJointForcedDiffs > 0) {
            causes.add("TRACKED_JOINT_CPU_DIFF_CHURN");
        }
        if (companionDraws > 0) {
            causes.add("TIER3_COMPANION_FALLBACK");
        }
        if (fallbackAppended > 0 && copyOnAppendEntries == 0) {
            causes.add("SHADOW_CPU_FALLBACK_COLLECT");
        }
        if (slow && unaccountedRenderUs > 8_000L && unaccountedRenderUs > inRenderUs / 2L) {
            causes.add("EXTERNAL_NON_NUCLEUS_RENDER_HEAVY");
        }
        if (slow && outsideRenderUs > 8_000L && outsideRenderUs > (dtUs * 45L) / 100L
                && clientTickUs < outsideRenderUs / 2L) {
            causes.add("SWAP_OR_GPU_QUEUE_STALL");
        }
        if (clientTickUs > 6_000L) {
            causes.add("CLIENT_TICK_SPIKE");
        }
        if (gcCountDelta > 0L && gcTimeMsDelta >= 5L) {
            causes.add("JVM_GC_PAUSE");
        }
        return causes;
    }

    List<Map<String, Object>> topMeshesList(int limit) {
        if (meshes.isEmpty()) return null;
        meshes.sort(Comparator.comparingLong((MeshHotspot m) -> m.cpuUs)
                .thenComparingLong((MeshHotspot m) -> m.uploadBytes)
                .reversed());
        int n = Math.min(limit, meshes.size());
        List<Map<String, Object>> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(meshes.get(i).toMap());
        }
        return out;
    }
}

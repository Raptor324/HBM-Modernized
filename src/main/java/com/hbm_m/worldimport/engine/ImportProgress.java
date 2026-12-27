package com.hbm_m.worldimport.engine;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Thread-safe live progress snapshot shared between the worker pool and client progress screen. */
public final class ImportProgress {

    public static final class DimProgress {
        public final AtomicInteger done = new AtomicInteger();
        public final AtomicInteger total = new AtomicInteger();

        public float fraction() {
            int t = total.get();
            return t <= 0 ? 1.0f : Math.min(1.0f, (float) done.get() / (float) t);
        }
    }

    private volatile String phase = "idle";
    private final Map<String, DimProgress> byDimension = new ConcurrentHashMap<>();
    public final AtomicInteger regionsDone = new AtomicInteger();
    public final AtomicInteger regionsTotal = new AtomicInteger();
    public final AtomicInteger chunksConverted = new AtomicInteger();
    public final AtomicInteger machinesConverted = new AtomicInteger();
    public final AtomicInteger stacksConverted = new AtomicInteger();
    public final AtomicInteger leftoversParked = new AtomicInteger();
    public final AtomicBoolean cancelRequested = new AtomicBoolean(false);
    public final AtomicBoolean finished = new AtomicBoolean(false);
    public volatile String error;

    public String phase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }

    public DimProgress dimension(String dimId) {
        return byDimension.computeIfAbsent(dimId, k -> new DimProgress());
    }

    public Map<String, DimProgress> dimensions() {
        return byDimension;
    }

    public float overallFraction() {
        int total = regionsTotal.get();
        if (total <= 0) return finished.get() ? 1.0f : 0.0f;
        return Math.min(1.0f, (float) regionsDone.get() / (float) total);
    }

    public void requestCancel() {
        cancelRequested.set(true);
    }

    public boolean isCancelled() {
        return cancelRequested.get();
    }
}

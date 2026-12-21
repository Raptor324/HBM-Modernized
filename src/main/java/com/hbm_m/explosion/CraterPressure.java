package com.hbm_m.explosion;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;

/** Server-thread admission control. Never pause work needed to release existing tickets. */
public final class CraterPressure {
    private static final MemoryPoolMXBean OLD = ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(pool -> pool.getType() == java.lang.management.MemoryType.HEAP)
            .filter(pool -> pool.getName().endsWith("Old Gen")
                    || pool.getName().endsWith("Tenured Gen")
                    || pool.getName().endsWith("Old Generation"))
            .findFirst().orElse(null);
    private static final boolean CONSERVATIVE_FALLOUT = OLD == null || OLD.getName().contains("ZGC");
    private static long next;
    private static boolean limited;

    private CraterPressure() {}

    static int heapBudget(int perGiB, int minimum, int maximum) {
        return (int) Math.max(minimum, Math.min(maximum, Runtime.getRuntime().maxMemory() * perGiB >> 30));
    }

    /** Avoid adding a wide FULL halo while the previous wave is still being saved. */
    public static int falloutWindow(int configured) {
        return constrained() ? Math.min(configured, CONSERVATIVE_FALLOUT ? 8 : 24) : configured;
    }

    public static boolean constrained() {
        long now = System.nanoTime();
        if (next != 0 && now - next < 0) return limited;
        next = now + 250_000_000L;
        Runtime rt = Runtime.getRuntime();
        long max = rt.maxMemory();
        long used = rt.totalMemory() - rt.freeMemory();
        var usage = OLD == null ? null : OLD.getUsage();
        long old = usage == null ? 0 : usage.getUsed();
        boolean high = old > max * 65 / 100 || used > max * 90 / 100;
        if (limited) high |= old > max * 55 / 100 || used > max * 75 / 100;
        if (limited != high) {
            limited = high;
            com.hbm_m.main.MainRegistry.LOGGER.debug("[MK5-HEAP] limited={} oldMiB={} usedMiB={}",
                    limited, old >> 20, used >> 20);
        }
        return limited;
    }
}

package com.hbm_m.explosion;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** Local integrated-server handoff only. Never transfer world references or accept network results. */
public final class CraterCompute {
    private CraterCompute() {}
    public enum Tier { CPU, COMPUTE, PERSISTENT }
    public static volatile Tier tier = Tier.CPU;
    public static final int LIMIT = 8192;
    public record Batch(double[] input, CompletableFuture<int[]> result) {}
    private static final AtomicReference<Batch> slot = new AtomicReference<>();

    public static Batch claim() {
        return slot.getAndSet(null);
    }

    static boolean available(int count) {
        return tier != Tier.CPU && count >= 512 && count <= LIMIT && slot.get() == null;
    }

    static CompletableFuture<int[]> offer(double[] input) {
        Batch batch = new Batch(input, new CompletableFuture<>());
        if (!slot.compareAndSet(null, batch)) return null;
        batch.result.completeOnTimeout(null, 50, java.util.concurrent.TimeUnit.MILLISECONDS)
                .whenComplete((r, t) -> slot.compareAndSet(batch, null));
        return batch.result;
    }

    // CPU reference for the first 16 DDA crossings. Equal distances prefer Z, then Y.
    public static int reference(double[] a, int i) {
        double x = a[i], y = a[i+1], z = a[i+2];
        int path = 0;
        for (int bit = 0; bit < 32; bit += 2) {
            if (x < y && x < z) x += a[i+3];
            else if (y < z) {
                path |= 1 << bit;
                y += a[i+4];
            } else {
                path |= 2 << bit;
                z += a[i+5];
            }
        }
        return path;
    }
}

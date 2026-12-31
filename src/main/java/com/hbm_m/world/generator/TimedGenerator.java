package com.hbm_m.world.generator;

import java.util.ArrayDeque;

import net.minecraft.world.level.LevelAccessor;

/**
 * 1:1 {@code com.hbm.world.generator.TimedGenerator}: build jobs in order. Port: the original processed the
 * list across multiple ticks (10 ms per tick); here they run together via {@link #runAll()} in the build buffer -
 * same order, same result.
 */
public class TimedGenerator {

    private static final ThreadLocal<ArrayDeque<ITimedJob>> operations = ThreadLocal.withInitial(ArrayDeque::new);

    public static void addOp(LevelAccessor world, ITimedJob job) {
        operations.get().add(job);
    }

    /** Processes all jobs, including those newly queued during execution. */
    public static void runAll() {
        ArrayDeque<ITimedJob> list = operations.get();
        while (!list.isEmpty()) {
            list.poll().work();
        }
    }

    /** Discards leftover jobs (after errors). */
    public static void clear() {
        operations.get().clear();
    }

    public interface ITimedJob {
        void work();
    }
}

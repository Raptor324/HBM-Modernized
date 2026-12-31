// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Ported from NTM Next (com.hbm.util.ObjectPool, com.hbm.lib.TLPool,
// com.hbm.lib.queues.MpscUnboundedXaddArrayLongQueue), commit 3f9a261a.
// The original's Unsafe/JCTools variants are replaced with simple JDK 17 structures
// (same semantics: pool with reset, MPSC long queue with EMPTY sentinel).

package com.hbm_m.radiation.ntmnext;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class Pools {

    private Pools() {}

    /** Simple non-thread-safe object pool (server thread or during simulation only). */
    static final class ObjectPool<T> {
        private final Object[] pool;
        private final Supplier<? extends T> factory;
        private final Consumer<? super T> reset;
        private int size;

        ObjectPool(Supplier<? extends T> factory, Consumer<? super T> reset, int cap) {
            this.factory = Objects.requireNonNull(factory);
            this.reset = Objects.requireNonNull(reset);
            if (cap < 1) throw new IllegalArgumentException("cap must be >= 1");
            this.pool = new Object[cap];
        }

        @SuppressWarnings("unchecked")
        T borrow() {
            if (size != 0) {
                int index = --size;
                T t = (T) pool[index];
                pool[index] = null;
                return t;
            }
            T t = factory.get();
            if (t == null) throw new NullPointerException();
            return t;
        }

        void recycle(T t) {
            if (t == null) throw new NullPointerException();
            reset.accept(t);
            if (size == pool.length) return;
            pool[size++] = t;
        }

        void clear() {
            Arrays.fill(pool, 0, size, null);
            size = 0;
        }
    }

    /**
     * Thread-safe pool (replaces TLPool). Used concurrently by rebuild tasks.
     * A ThreadLocal pre-cache as in the original is unnecessary for the pocket arrays.
     */
    static final class ConcurrentPool<T> {
        private final ConcurrentLinkedQueue<T> shared = new ConcurrentLinkedQueue<>();
        private final AtomicInteger size = new AtomicInteger();
        private final Supplier<? extends T> factory;
        private final Consumer<? super T> reset;
        private final int cap;

        ConcurrentPool(Supplier<? extends T> factory, Consumer<? super T> reset, int cap) {
            this.factory = Objects.requireNonNull(factory);
            this.reset = Objects.requireNonNull(reset);
            this.cap = cap;
        }

        T borrow() {
            T t = shared.poll();
            if (t != null) {
                size.decrementAndGet();
                return t;
            }
            t = factory.get();
            if (t == null) throw new NullPointerException();
            return t;
        }

        void recycle(T t) {
            if (t == null) throw new NullPointerException();
            reset.accept(t);
            if (size.incrementAndGet() <= cap) shared.offer(t);
            else size.decrementAndGet();
        }
    }

    /**
     * Multi-producer long queue with {@link #EMPTY} as the empty sentinel. Producers are the
     * sim workers (fog/destruction); consumer is the server thread.
     */
    static final class LongQueue {
        static final long EMPTY = Long.MIN_VALUE;

        private final LongArrayFIFOQueue queue;

        LongQueue(int initialCapacity) {
            this.queue = new LongArrayFIFOQueue(initialCapacity);
        }

        boolean offer(long v) {
            if (v == EMPTY) {
                throw new IllegalArgumentException("Long.MIN_VALUE is reserved as EMPTY sentinel");
            }
            synchronized (queue) {
                queue.enqueue(v);
            }
            return true;
        }

        long poll() {
            synchronized (queue) {
                return queue.isEmpty() ? EMPTY : queue.dequeueLong();
            }
        }

        /** {@code trim} frees memory as in the original. */
        void clear(boolean trim) {
            synchronized (queue) {
                queue.clear();
                if (trim) queue.trim();
            }
        }
    }
}

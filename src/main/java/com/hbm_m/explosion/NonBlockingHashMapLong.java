// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 mlbv <51232730+mlbv@users.noreply.github.com>
// SPDX-License-Identifier: LGPL-3.0-only
// Ported from the NTM Next project (MK5 crater generation system).
package com.hbm_m.explosion;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongFunction;

/**
 * Минимальный конкурентный map с long-ключами над ConcurrentHashMap.
 * API-поверхность — ровно то, что использует движок взрыва MK5.
 */
public class NonBlockingHashMapLong<T> {

    // Rays revisit the same chunk thousands of times. Cache only immutable
    // boxed keys, never values: removal and replacement remain visible to readers.
    private static final ThreadLocal<Long[]> READ_KEYS = ThreadLocal.withInitial(() -> new Long[1024]);

    private static Long readKey(long key) {
        long mixed = mix(key);
        Long[] keys = READ_KEYS.get();
        int slot = Long.hashCode(mixed) & (keys.length - 1);
        Long boxed = keys[slot];
        if (boxed == null || boxed.longValue() != mixed) {
            boxed = mixed;
            keys[slot] = boxed;
        }
        return boxed;
    }

    private final ConcurrentHashMap<Long, T> backing;
    private final T defaultReturnValue;

    public NonBlockingHashMapLong(int expectedSize) {
        this.backing = new ConcurrentHashMap<>(Math.max(16, expectedSize));
        this.defaultReturnValue = null;
    }

    // Long.hashCode(ChunkPos.asLong(x,z)) == x ^ z. Around the origin that
    // puts thousands of nearby chunks into just a few dozen tree bins.
    // XOR leaves z unchanged, so the same operation decodes iterated keys.
    private static long mix(long key) {
        int z = (int) (key >>> 32);
        return key ^ Integer.toUnsignedLong(z * 0x9E3779B9);
    }

    public T get(long key) {
        return backing.get(readKey(key));
    }

    public T put(long key, T value) {
        return backing.put(mix(key), value);
    }

    public T putIfAbsent(long key, T value) {
        return backing.putIfAbsent(mix(key), value);
    }

    public T remove(long key) {
        return backing.remove(mix(key));
    }

    public T computeIfAbsent(long key, LongFunction<? extends T> mapping) {
        return backing.computeIfAbsent(mix(key), ignored -> mapping.apply(key));
    }

    public boolean containsKey(long key) {
        return backing.containsKey(readKey(key));
    }

    public boolean isEmpty() {
        return backing.isEmpty();
    }

    public int size() {
        return backing.size();
    }

    public void clear() {
        backing.clear();
    }

    /** Копия набора ключей; порядок произвольный. */
    public long[] keySetLong() {
        return backing.keySet().stream().mapToLong(NonBlockingHashMapLong::mix).toArray();
    }

    public Iterable<Long> keySet() {
        return () -> backing.keySet().stream().mapToLong(NonBlockingHashMapLong::mix).iterator();
    }

    public T defaultReturnValue() {
        return defaultReturnValue;
    }
}

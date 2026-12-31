package com.hbm_m.worldimport.engine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

/**
 * Unpacks a chunk section's {@code block_states} palette + packed {@code long[]} into 4096 indices,
 * and repacks with palette deduplication using vanilla {@code max(4, ceilLog2(n))} bit layout
 * with no entries spanning across longs.
 */
public final class PackedSection {

    public static final int SIZE = 4096;
    public final ListTag palette;
    public final int[] index = new int[SIZE];

    public PackedSection(CompoundTag blockStates) {
        this.palette = blockStates.getList("palette", Tag.TAG_COMPOUND).copy();
        long[] data = blockStates.getLongArray("data");
        int bits = bitsForPalette(palette.size());
        if (bits == 0 || data.length == 0) {
            return;
        }
        int perLong = 64 / bits;
        long mask = (1L << bits) - 1L;
        for (int i = 0; i < SIZE; i++) {
            int li = i / perLong;
            if (li >= data.length) break;
            int shift = (i % perLong) * bits;
            int value = (int) ((data[li] >>> shift) & mask);
            index[i] = value >= 0 && value < palette.size() ? value : 0;
        }
    }

    public static int bitsForPalette(int paletteSize) {
        return paletteSize <= 1 ? 0 : Math.max(4, Mth.ceillog2(paletteSize));
    }

    public static int indexOf(int x, int y, int z) {
        return ((y & 15) * 16 + (z & 15)) * 16 + (x & 15);
    }

    /** Deduplicates palette entries, drops unused ones, and writes palette + data back. */
    public void store(CompoundTag blockStates) {
        ListTag merged = new ListTag();
        int[] remap = new int[palette.size()];
        boolean[] used = new boolean[palette.size()];
        for (int idx : index) {
            if (idx >= 0 && idx < used.length) {
                used[idx] = true;
            }
        }
        for (int i = 0; i < palette.size(); i++) {
            remap[i] = -1;
            if (!used[i]) continue;
            Tag entry = palette.get(i);
            int found = merged.indexOf(entry);
            if (found < 0) {
                merged.add(entry.copy());
                found = merged.size() - 1;
            }
            remap[i] = found;
        }
        if (merged.isEmpty()) {
            CompoundTag air = new CompoundTag();
            air.putString("Name", "minecraft:air");
            merged.add(air);
        }
        blockStates.put("palette", merged);
        int bits = bitsForPalette(merged.size());
        if (bits == 0) {
            blockStates.remove("data");
            return;
        }
        int perLong = 64 / bits;
        long[] data = new long[(SIZE + perLong - 1) / perLong];
        for (int i = 0; i < SIZE; i++) {
            int orig = index[i];
            int mapped = (orig >= 0 && orig < remap.length && remap[orig] >= 0) ? remap[orig] : 0;
            data[i / perLong] |= (long) mapped << ((i % perLong) * bits);
        }
        blockStates.putLongArray("data", data);
    }
}

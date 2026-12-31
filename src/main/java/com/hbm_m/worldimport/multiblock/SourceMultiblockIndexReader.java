package com.hbm_m.worldimport.multiblock;

import com.hbm_m.worldimport.engine.AtomicFileIo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads {@code <dim>/data/hbm_multiblock_core_index.dat} containing paired {@code long} entries
 * {@code [cellPos, corePos, ...]} and returns {@code corePos -> List<cellPos>}.
 */
public final class SourceMultiblockIndexReader {

    public static final String INDEX_FILE = "hbm_multiblock_core_index.dat";

    private SourceMultiblockIndexReader() {}

    public static Path indexPath(Path dimDir) {
        Path data = dimDir.resolve("data");
        Path prefixed = data.resolve("hbm_" + INDEX_FILE);
        return Files.isRegularFile(prefixed) ? prefixed : data.resolve(INDEX_FILE);
    }

    public static Map<Long, List<Long>> read(Path dimDir) {
        Map<Long, List<Long>> byCore = new HashMap<>();
        Path file = indexPath(dimDir);
        if (!Files.isRegularFile(file)) return byCore;
        try {
            CompoundTag root = AtomicFileIo.readCompressedOrNull(file);
            if (root == null) return byCore;
            CompoundTag data = root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
            Tag raw = data.get("entries");
            if (raw instanceof LongArrayTag arr) {
                long[] entries = arr.getAsLongArray();
                for (int i = 0; i + 1 < entries.length; i += 2) {
                    byCore.computeIfAbsent(entries[i + 1], k -> new ArrayList<>()).add(entries[i]);
                }
            } else if (raw instanceof ListTag list) {
                for (int i = 0; i + 1 < list.size(); i += 2) {
                    if (list.get(i) instanceof LongTag cell && list.get(i + 1) instanceof LongTag core) {
                        byCore.computeIfAbsent(com.hbm_m.worldimport.engine.ImportIoCompat.asLong(core), k -> new ArrayList<>())
                                .add(com.hbm_m.worldimport.engine.ImportIoCompat.asLong(cell));
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return byCore;
    }
}

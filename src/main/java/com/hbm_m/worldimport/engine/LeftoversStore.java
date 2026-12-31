package com.hbm_m.worldimport.engine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Persistent store for unconvertible blocks, block entities, items, entities, and extra NBT data
 * at {@code data/hbm_m_import_leftovers.dat}. Workers buffer into per-unit shards under
 * {@code data/hbm_m_import_shards/}, merged atomically at the end of the FILES phase.
 * No automatic refund chests are ever spawned in-world.
 */
public final class LeftoversStore {

    public static final String FILE_RELATIVE = "data/hbm_m_import_leftovers.dat";
    public static final String SHARDS_RELATIVE = "data/hbm_m_import_shards";

    private final Path file;
    private final Path shardsDir;
    private final ListTag records = new ListTag();

    public LeftoversStore(Path worldDir) throws IOException {
        this.file = worldDir.resolve(FILE_RELATIVE);
        this.shardsDir = worldDir.resolve(SHARDS_RELATIVE);
        CompoundTag existing = AtomicFileIo.readCompressedOrNull(file);
        if (existing != null) {
            records.addAll(existing.getList("records", Tag.TAG_COMPOUND));
        }
    }

    public static Path pathFor(Path worldDir) {
        return worldDir.resolve(FILE_RELATIVE);
    }

    public synchronized void park(String kind, String where, String id, @Nullable Tag nbt) {
        CompoundTag rec = new CompoundTag();
        rec.putString("kind", kind);
        rec.putString("where", where);
        rec.putString("id", id);
        if (nbt != null) rec.put("nbt", nbt.copy());
        records.add(rec);
    }

    public synchronized void parkAll(ListTag shardRecords) {
        for (int i = 0; i < shardRecords.size(); i++) {
            records.add(shardRecords.getCompound(i).copy());
        }
    }

    public synchronized int size() {
        return records.size();
    }

    public synchronized ListTag records() {
        return records.copy();
    }

    public synchronized Map<String, Integer> summaryByKind() {
        Map<String, Integer> out = new TreeMap<>();
        for (int i = 0; i < records.size(); i++) {
            String kind = records.getCompound(i).getString("kind");
            out.merge(kind.isEmpty() ? "unknown" : kind, 1, Integer::sum);
        }
        return out;
    }

    /** Writes a worker shard atomically (for crash safety during parallel region conversion). */
    public void writeShard(String unitName, ListTag shardRecords) throws IOException {
        if (shardRecords.isEmpty()) return;
        String safe = unitName.replaceAll("[^a-zA-Z0-9._-]", "_");
        CompoundTag root = new CompoundTag();
        root.put("records", shardRecords);
        AtomicFileIo.writeCompressedAtomic(shardsDir.resolve(safe + ".dat"), root);
    }

    /** Merges any shards on disk into the main leftovers file atomically and removes merged shards. */
    public synchronized void mergeShardsAndSave() throws IOException {
        if (Files.isDirectory(shardsDir)) {
            List<Path> shards;
            try (Stream<Path> s = Files.list(shardsDir)) {
                shards = s.filter(p -> p.getFileName().toString().endsWith(".dat")).sorted().toList();
            }
            for (Path shard : shards) {
                CompoundTag tag = AtomicFileIo.readCompressedOrNull(shard);
                if (tag != null) {
                    parkAll(tag.getList("records", Tag.TAG_COMPOUND));
                }
            }
            save();
            for (Path shard : shards) {
                Files.deleteIfExists(shard);
            }
            try (Stream<Path> rem = Files.list(shardsDir)) {
                if (rem.findAny().isEmpty()) {
                    Files.deleteIfExists(shardsDir);
                }
            }
        } else {
            save();
        }
    }

    public synchronized void save() throws IOException {
        if (records.isEmpty() && !Files.isRegularFile(file)) return;
        CompoundTag root = new CompoundTag();
        root.put("records", records);
        AtomicFileIo.writeCompressedAtomic(file, root);
    }

    /**
     * Extracts up to {@code maxCount} raw saved stack tags from leftover records of kind {@code "stack"}.
     * Extracted records are removed from the store so they are not duplicated.
     */
    public synchronized List<CompoundTag> drainStacks(int maxCount) {
        List<CompoundTag> out = new ArrayList<>();
        ListTag remaining = new ListTag();
        for (int i = 0; i < records.size(); i++) {
            CompoundTag rec = records.getCompound(i);
            if (out.size() < maxCount && "stack".equals(rec.getString("kind")) && rec.contains("nbt", Tag.TAG_COMPOUND)) {
                out.add(rec.getCompound("nbt").copy());
            } else {
                remaining.add(rec);
            }
        }
        records.clear();
        records.addAll(remaining);
        return out;
    }

    /** Re-inserts unclaimed stacks back into the store if a container/inventory was full. */
    public synchronized void putBackStacks(List<CompoundTag> stacks) {
        for (CompoundTag stack : stacks) {
            park("stack", "unclaimed", stack.getString("id"), stack);
        }
    }
}

package com.hbm_m.worldimport.engine;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

/**
 * Windows-safe atomic region file ({@code .mca} + external {@code .mcc}) rewriter.
 * <p>Writes all chunks to a per-file temporary {@code .mca.tmp} inside a scratch folder,
 * <b>completely closes BOTH input and output {@link RegionFile} handles</b> before committing
 * leftover shards and replacing the original files via {@link Files#move}.
 */
public final class RegionRewriter {

    public static final String SCRATCH_DIR_NAME = ".hbm_m_import_tmp";

    public interface ChunkCallback {
        /** Return converted chunk NBT, or {@code null} to keep unchanged. */
        @Nullable CompoundTag convert(ChunkPos pos, CompoundTag chunk, ListTag shardLeftovers);
    }

    private RegionRewriter() {}

    /** Read-only chunk iterator that never opens the region file for writing. */
    public static void readOnly(Path file, BiPredicate<ChunkPos, CompoundTag> visitor) throws IOException {
        String[] parts = file.getFileName().toString().split("\\.");
        if (parts.length < 4) return;
        int rx = Integer.parseInt(parts[1]);
        int rz = Integer.parseInt(parts[2]);
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            if (raf.length() < 4096) return;
            byte[] header = new byte[4096];
            raf.readFully(header);
            for (int i = 0; i < 1024; i++) {
                int entry = ((header[i * 4] & 0xFF) << 24)
                        | ((header[i * 4 + 1] & 0xFF) << 16)
                        | ((header[i * 4 + 2] & 0xFF) << 8)
                        | (header[i * 4 + 3] & 0xFF);
                long start = (long) (entry >>> 8) * 4096L;
                if (entry == 0 || start + 5 > raf.length()) continue;
                ChunkPos pos = new ChunkPos(rx * 32 + (i & 31), rz * 32 + (i >> 5));
                raf.seek(start);
                int length = raf.readInt();
                int type = raf.readUnsignedByte();
                RegionFileVersion version = RegionFileVersion.fromId(type & 0x7F);
                boolean external = (type & 0x80) != 0;
                if (version == null || (!external && (length < 1 || start + 4 + length > raf.length()))) continue;
                byte[] bytes = new byte[external ? 0 : length - 1];
                if (bytes.length > 0) raf.readFully(bytes);
                Path mcc = file.resolveSibling("c." + pos.x + "." + pos.z + ".mcc");
                if (external && !Files.isRegularFile(mcc)) continue;
                CompoundTag tag;
                try (InputStream raw = external ? Files.newInputStream(mcc) : new ByteArrayInputStream(bytes);
                     DataInputStream in = new DataInputStream(version.wrap(raw))) {
                    tag = NbtIo.read(in);
                } catch (IOException | RuntimeException e) {
                    continue;
                }
                if (tag != null && !visitor.test(pos, tag)) return;
            }
        }
    }

    /**
     * Rewrites one {@code .mca} file safely. Returns number of changed chunks.
     * Both input and output {@link RegionFile} instances are closed before {@link Files#move}.
     */
    public static int rewrite(Path file, String unitName, LeftoversStore leftovers, ChunkCallback callback) throws IOException {
        Path parent = file.getParent();
        if (parent == null) return 0;
        Path scratch = parent.resolve(SCRATCH_DIR_NAME).resolve(file.getFileName().toString());
        clearDirectory(scratch);
        Files.createDirectories(scratch);

        Path tmpMca = scratch.resolve(file.getFileName().toString() + ".tmp");
        int changed = 0;
        ListTag shard = new ListTag();
        byte[] raw = null;
        RegionFileVersion version = detectVersion(file);

        try {
            // 1. Open, read, convert, and write all chunks; BOTH RegionFiles close at end of try-with-resources.
            try (RegionFile in = ImportIoCompat.openRegionFile(file, parent, version, false);
                 RegionFile out = ImportIoCompat.openRegionFile(tmpMca, scratch, version, false)) {
                List<ChunkPos> listed = listedChunks(in, file);
                Set<ChunkPos> readable = new HashSet<>(listed);

                for (ChunkPos pos : allocatedChunks(file)) {
                    if (readable.contains(pos)) continue;
                    if (raw == null) raw = Files.readAllBytes(file);
                    parkChunk(shard, unitName, pos, "unreadable_header", new ByteArrayTag(readRawSector(raw, pos)));
                    changed++;
                }

                for (ChunkPos pos : listed) {
                    CompoundTag tag;
                    try {
                        try (DataInputStream dis = in.getChunkDataInputStream(pos)) {
                            tag = dis == null ? null : NbtIo.read(dis);
                        }
                    } catch (IOException | RuntimeException e) {
                        if (raw == null) raw = Files.readAllBytes(file);
                        parkChunk(shard, unitName, pos, "unreadable: " + e, new ByteArrayTag(readRawSector(raw, pos)));
                        changed++;
                        continue;
                    }
                    if (tag == null) {
                        if (raw == null) raw = Files.readAllBytes(file);
                        parkChunk(shard, unitName, pos, "unreadable: empty", new ByteArrayTag(readRawSector(raw, pos)));
                        changed++;
                        continue;
                    }

                    CompoundTag next;
                    try {
                        next = callback.convert(pos, tag.copy(), shard);
                    } catch (RuntimeException e) {
                        parkChunk(shard, unitName, pos, "conversion_error: " + e, tag);
                        next = null;
                        changed++;
                    }

                    if (next != null) changed++;
                    try (DataOutputStream dos = out.getChunkDataOutputStream(pos)) {
                        NbtIo.write(next != null ? next : tag, dos);
                    }
                }
            }
            // 2. Both RegionFile handles are now fully closed — safe for Windows Files.move!
            if (!shard.isEmpty()) {
                leftovers.writeShard(unitName, shard);
            }
            if (changed > 0) {
                try (Stream<Path> extra = Files.list(scratch)) {
                    for (Path mcc : extra.filter(p -> p.getFileName().toString().endsWith(".mcc")).toList()) {
                        Files.move(mcc, parent.resolve(mcc.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                AtomicFileIo.moveReplacing(tmpMca, file);
            }
            return changed;
        } finally {
            clearDirectory(scratch);
            // Remove empty scratch root if no other workers are using it.
            Path scratchRoot = parent.resolve(SCRATCH_DIR_NAME);
            if (Files.isDirectory(scratchRoot)) {
                try (Stream<Path> rem = Files.list(scratchRoot)) {
                    if (rem.findAny().isEmpty()) {
                        Files.deleteIfExists(scratchRoot);
                    }
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void parkChunk(ListTag shard, String unitName, ChunkPos pos, String why, Tag data) {
        CompoundTag rec = new CompoundTag();
        rec.putString("kind", "chunk");
        rec.putString("where", unitName + " chunk " + pos.x + "," + pos.z);
        rec.putString("id", why);
        rec.put("nbt", data.copy());
        shard.add(rec);
    }

    private static List<ChunkPos> listedChunks(RegionFile region, Path file) {
        String[] parts = file.getFileName().toString().split("\\.");
        int rx = Integer.parseInt(parts[1]);
        int rz = Integer.parseInt(parts[2]);
        List<ChunkPos> out = new ArrayList<>();
        for (int i = 0; i < 1024; i++) {
            ChunkPos pos = new ChunkPos(rx * 32 + (i & 31), rz * 32 + (i >> 5));
            if (region.hasChunk(pos)) out.add(pos);
        }
        return out;
    }

    private static List<ChunkPos> allocatedChunks(Path file) throws IOException {
        String[] parts = file.getFileName().toString().split("\\.");
        int rx = Integer.parseInt(parts[1]);
        int rz = Integer.parseInt(parts[2]);
        byte[] header;
        try (InputStream in = Files.newInputStream(file)) {
            header = in.readNBytes(4096);
        }
        List<ChunkPos> out = new ArrayList<>();
        for (int i = 0; i < 1024 && i * 4 + 3 < header.length; i++) {
            int entry = ((header[i * 4] & 0xFF) << 24)
                    | ((header[i * 4 + 1] & 0xFF) << 16)
                    | ((header[i * 4 + 2] & 0xFF) << 8)
                    | (header[i * 4 + 3] & 0xFF);
            if (entry != 0) out.add(new ChunkPos(rx * 32 + (i & 31), rz * 32 + (i >> 5)));
        }
        return out;
    }

    private static RegionFileVersion detectVersion(Path file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            for (int i = 0; i < 1024 && i * 4L + 4 <= raf.length(); i++) {
                raf.seek(i * 4L);
                int entry = raf.readInt();
                long start = (long) (entry >>> 8) * 4096L;
                if (entry == 0 || start + 5 > raf.length()) continue;
                raf.seek(start + 4);
                RegionFileVersion v = RegionFileVersion.fromId(raf.readUnsignedByte() & 0x7F);
                if (v != null) return v;
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return RegionFileVersion.VERSION_DEFLATE;
    }

    private static byte[] readRawSector(byte[] raw, ChunkPos pos) {
        if (raw.length < 4096) return new byte[0];
        int index = (pos.x & 31) + (pos.z & 31) * 32;
        int entry = ((raw[index * 4] & 0xFF) << 24)
                | ((raw[index * 4 + 1] & 0xFF) << 16)
                | ((raw[index * 4 + 2] & 0xFF) << 8)
                | (raw[index * 4 + 3] & 0xFF);
        long start = (long) (entry >>> 8) * 4096L;
        if (start + 5 > raw.length) return new byte[0];
        int length = ((raw[(int) start] & 0xFF) << 24)
                | ((raw[(int) start + 1] & 0xFF) << 16)
                | ((raw[(int) start + 2] & 0xFF) << 8)
                | (raw[(int) start + 3] & 0xFF);
        long end = Math.min(raw.length, start + 4 + Math.max(0, length));
        return Arrays.copyOfRange(raw, (int) start, (int) end);
    }

    private static void clearDirectory(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.toList()) {
                Files.deleteIfExists(p);
            }
            Files.deleteIfExists(dir);
        } catch (IOException ignored) {
        }
    }
}

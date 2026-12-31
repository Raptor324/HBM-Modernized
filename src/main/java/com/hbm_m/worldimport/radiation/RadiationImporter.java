package com.hbm_m.worldimport.radiation;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.worldimport.engine.AtomicFileIo;
import com.hbm_m.worldimport.engine.DimensionScanner;
import com.hbm_m.worldimport.engine.RegionRewriter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads external chunk radiation from BOTH storage formats:
 * <ul>
 *   <li>Sidecar region files: {@code <dim>/hbm_radiation/r.X.Z.mca} ({@code byte[] p}, binary payload v1)</li>
 *   <li>Legacy SavedData blob: {@code <dim>/data/hbm_radiation.dat} ({@code chunks -> s -> d})</li>
 * </ul>
 * Aggregates pocket densities safely (section-averaged + active-section-weighted, never {@code max()}),
 * filters {@code NaN}/{@code Infinity}/non-positive values, and clamps to {@code [0, maxRad]}.
 */
public final class RadiationImporter {

    private static final byte PAYLOAD_VERSION = 1;
    private static final int MAX_POCKETS = 4096;
    private static final int MAX_SECTIONS = 1024;
    private static final float NOISE_FLOOR = 0.01f;

    private RadiationImporter() {}

    /** Loads ambient radiation per chunk ({@link ChunkPos#toLong}) for one dimension folder. */
    public static Map<Long, Float> loadDimensionRadiation(Path dimDir) {
        Map<Long, Float> result = new HashMap<>();
        float maxRad = resolveMaxRad();

        // 1. Legacy SavedData blob (if present).
        Path legacyFile = dimDir.resolve("data").resolve("hbm_radiation.dat");
        if (Files.isRegularFile(legacyFile)) {
            try {
                CompoundTag root = AtomicFileIo.readCompressedOrNull(legacyFile);
                if (root != null) {
                    CompoundTag data = root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
                    ListTag chunks = data.getList("chunks", Tag.TAG_COMPOUND);
                    for (int i = 0; i < chunks.size(); i++) {
                        CompoundTag chunkRow = chunks.getCompound(i);
                        long chunkKey = chunkRow.getLong("c");
                        ListTag secs = chunkRow.getList("s", Tag.TAG_COMPOUND);
                        double[][] sections = new double[secs.size()][];
                        for (int s = 0; s < secs.size(); s++) {
                            ListTag dList = secs.getCompound(s).getList("d", Tag.TAG_DOUBLE);
                            double[] vals = new double[dList.size()];
                            for (int p = 0; p < dList.size(); p++) {
                                vals[p] = com.hbm_m.worldimport.engine.ImportIoCompat.getDouble(dList, p);
                            }
                            sections[s] = vals;
                        }
                        float amb = aggregatePockets(sections, maxRad);
                        if (amb > 0.0f) result.put(chunkKey, amb);
                    }
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }

        // 2. Sidecar region files (preferred / newer format; overrides legacy for same chunk).
        Path sidecarDir = dimDir.resolve("hbm_radiation");
        if (Files.isDirectory(sidecarDir)) {
            try {
                for (Path file : DimensionScanner.regionFiles(sidecarDir)) {
                    RegionRewriter.readOnly(file, (pos, tag) -> {
                        if (tag.contains("p", Tag.TAG_BYTE_ARRAY)) {
                            double[][] sections = decodePayload(tag.getByteArray("p"));
                            if (sections != null) {
                                float amb = aggregatePockets(sections, maxRad);
                                if (amb > 0.0f) result.put(pos.toLong(), amb);
                            }
                        }
                        return true;
                    });
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }

        return result;
    }

    /** Decodes binary version-1 chunk radiation payload ({@code byte[]}). */
    public static double[][] decodePayload(byte[] payload) {
        if (payload == null || payload.length < 5) return null;
        ByteBuffer buf = ByteBuffer.wrap(payload);
        try {
            if (buf.get() != PAYLOAD_VERSION) return null;
            int present = buf.getInt();
            if (present <= 0 || present > MAX_SECTIONS) return null;
            int[] indices = new int[present];
            double[][] rows = new double[present][];
            int highest = -1;
            for (int i = 0; i < present; i++) {
                int idx = buf.getInt();
                int pockets = buf.getInt();
                if (idx < 0 || idx >= MAX_SECTIONS || pockets < 0 || pockets > MAX_POCKETS) return null;
                double[] row = new double[pockets];
                for (int p = 0; p < pockets; p++) {
                    row[p] = buf.getDouble();
                }
                indices[i] = idx;
                rows[i] = row;
                if (idx > highest) highest = idx;
            }
            double[][] sections = new double[highest + 1][];
            for (int i = 0; i < present; i++) {
                sections[indices[i]] = rows[i];
            }
            return sections;
        } catch (BufferUnderflowException | NegativeArraySizeException e) {
            return null;
        }
    }

    /**
     * Safe pocket aggregation:
     * <ol>
     *   <li>Ignore non-finite ({@code NaN}/{@code Infinity}) and non-positive values.</li>
     *   <li>Average pockets within each section (prevents a single shielded hot room from poisoning the whole chunk).</li>
     *   <li>Compute weighted average across active non-empty sections.</li>
     *   <li>Drop noise below {@link #NOISE_FLOOR} and clamp to {@code [0, maxRad]}.</li>
     * </ol>
     */
    public static float aggregatePockets(double[][] sections, float maxRad) {
        if (sections == null || sections.length == 0) return 0.0f;
        double weightedSum = 0.0;
        int totalValidPockets = 0;
        int activeSections = 0;

        for (double[] row : sections) {
            if (row == null || row.length == 0) continue;
            double sectionSum = 0.0;
            int sectionCount = 0;
            for (double v : row) {
                if (!Double.isFinite(v) || v <= 0.0) continue;
                sectionSum += v;
                sectionCount++;
            }
            if (sectionCount > 0) {
                double sectionAvg = sectionSum / sectionCount;
                weightedSum += sectionAvg * sectionCount;
                totalValidPockets += sectionCount;
                activeSections++;
            }
        }

        if (activeSections == 0 || totalValidPockets == 0) return 0.0f;
        double raw = weightedSum / totalValidPockets;
        if (!Double.isFinite(raw) || raw < NOISE_FLOOR) return 0.0f;
        float cap = Float.isFinite(maxRad) && maxRad > 0.0f ? maxRad : 100000.0f;
        return (float) Math.min(cap, Math.max(0.0, raw));
    }

    private static float resolveMaxRad() {
        try {
            float m = ModClothConfig.get().maxRad;
            return Float.isFinite(m) && m > 0.0f ? m : 100000.0f;
        } catch (Throwable ignored) {
            return 100000.0f;
        }
    }
}

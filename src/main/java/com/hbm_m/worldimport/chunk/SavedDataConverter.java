package com.hbm_m.worldimport.chunk;

import com.hbm_m.worldimport.api.WorldImportExtension;
import com.hbm_m.worldimport.api.WorldImportExtensions;
import com.hbm_m.worldimport.engine.AtomicFileIo;
import com.hbm_m.worldimport.engine.ImportJournal;
import com.hbm_m.worldimport.engine.LeftoversStore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Reads external {@code data/hbm_*.dat} saved-data files per dimension.
 * Satellites are enqueued for the LIVE phase; Tom/Annihilator/unknown files are parked safely.
 */
public final class SavedDataConverter {

    private static final String STEP_ID = "saveddata@1";

    private SavedDataConverter() {}

    public static void convertDimension(
            String dimId,
            Path dimDir,
            ImportJournal journal,
            ListTag liveQueueOut,
            LeftoversStore leftovers
    ) throws IOException {
        Path dataDir = dimDir.resolve("data");
        if (!Files.isDirectory(dataDir)) return;

        List<Path> files;
        try (Stream<Path> s = Files.list(dataDir)) {
            files = s.filter(p -> {
                String name = p.getFileName().toString();
                return (name.startsWith("hbm_") || name.startsWith("ntmspace_"))
                        && name.endsWith(".dat") && !name.startsWith("hbm_m_");
            }).sorted().toList();
        }

        for (Path file : files) {
            if (journal.isDone(STEP_ID, file)) continue;
            String fileName = file.getFileName().toString();
            CompoundTag root;
            try {
                root = AtomicFileIo.readCompressedOrNull(file);
            } catch (IOException unreadable) {
                if (!fileName.startsWith("ntmspace_")) throw unreadable;
                leftovers.park("saved_data", dimId + " " + fileName, fileName,
                        new net.minecraft.nbt.ByteArrayTag(Files.readAllBytes(file)));
                journal.markDone(STEP_ID, file);
                continue;
            }
            if (root == null) {
                journal.markDone(STEP_ID, file);
                continue;
            }
            if (fileName.equals("hbm_satellites.dat")) {
                enqueueSatellites(dimId, root, liveQueueOut, leftovers);
            } else {
                leftovers.park("saved_data", dimId + " " + fileName, fileName, root);
            }
            for (WorldImportExtension ext : WorldImportExtensions.all()) {
                ext.onSavedData(dimId, dimDir, fileName, root);
            }
            journal.markDone(STEP_ID, file);
        }
    }

    private static void enqueueSatellites(String dimId, CompoundTag root, ListTag liveQueueOut, LeftoversStore leftovers) {
        CompoundTag data = root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
        ListTag sats = data.getList("sats", Tag.TAG_COMPOUND);
        for (int i = 0; i < sats.size(); i++) {
            CompoundTag entry = sats.getCompound(i);
            int freq = entry.getInt("freq");
            CompoundTag sat = entry.getCompound("sat");
            String satType = sat.getString("type");
            if (satType.contains("horizons") || satType.contains("gerald") || satType.isEmpty()) {
                CompoundTag rec = new CompoundTag();
                rec.putString("kind", "satellite");
                rec.putString("dim", dimId);
                rec.putInt("freq", freq);
                rec.putBoolean("used", sat.getBoolean("used"));
                synchronized (liveQueueOut) {
                    liveQueueOut.add(rec);
                }
            } else {
                leftovers.park("satellite", dimId + " freq=" + freq, satType, entry);
            }
        }
    }
}

package com.hbm_m.worldimport.detect;

import com.hbm_m.worldimport.engine.AtomicFileIo;
import com.hbm_m.worldimport.engine.DimensionScanner;
import com.hbm_m.worldimport.engine.ImportIoCompat;
import com.hbm_m.worldimport.engine.ImportState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Strict format detector for external {@code hbm:*} worlds.
 * <p>Deliberately ignores bare {@code hbm:*} IDs or {@code ModId == "hbm"} alone so incompatible
 * third-party ports are never misidentified and corrupted.
 */
public final class ExternalPortDetector {

    public enum Status {
        NONE,
        DETECTED,
        RESUME_NEEDED,
        VERSION_MISMATCH
    }

    public record Result(
            Status status,
            int worldDataVersion,
            String worldMcBranch,
            String currentMcBranch,
            String reason
    ) {
        public static Result none() {
            String cur = ImportIoCompat.mcBranchForDataVersion(ImportIoCompat.currentDataVersion());
            return new Result(Status.NONE, 0, "", cur, "");
        }

        public boolean shouldPrompt() {
            return status == Status.DETECTED || status == Status.RESUME_NEEDED || status == Status.VERSION_MISMATCH;
        }
    }

    private static final int SAMPLE_FILES = 32;
    private static final int SAMPLE_CHUNKS_PER_FILE = 16;
    private static final String[] SPECIFIC_CHUNK_MARKERS = {
            "hbm:fluid_amount",
            "hbm:battery_charge",
            "hbm:living_props"
    };

    private ExternalPortDetector() {}

    public static Result inspect(Path worldDir) {
        if (worldDir == null || !Files.isDirectory(worldDir)) return Result.none();
        if (ImportIoCompat.isModLoaded("hbm")) return Result.none();

        int currentDv = ImportIoCompat.currentDataVersion();
        String currentBranch = ImportIoCompat.mcBranchForDataVersion(currentDv);

        try {
            ImportState state = ImportState.read(worldDir);
            if (state != null) {
                if (state.status() == ImportState.Status.DONE || state.status() == ImportState.Status.LIVE_PENDING) {
                    return Result.none();
                }
                int dv = state.worldDataVersion() > 0 ? state.worldDataVersion() : readWorldDataVersion(worldDir);
                String worldBranch = dv > 0 ? ImportIoCompat.mcBranchForDataVersion(dv) : currentBranch;
                if (dv > 0 && !worldBranch.equals(currentBranch)) {
                    return new Result(Status.VERSION_MISMATCH, dv, worldBranch, currentBranch, "unfinished import from another Minecraft version");
                }
                return new Result(Status.RESUME_NEEDED, dv, worldBranch, currentBranch, "unfinished FILES phase");
            }

            String marker = findStrictFormatMarker(worldDir);
            if (marker == null) return Result.none();

            int dv = readWorldDataVersion(worldDir);
            String worldBranch = dv > 0 ? ImportIoCompat.mcBranchForDataVersion(dv) : currentBranch;
            if (dv > 0 && !worldBranch.equals(currentBranch)) {
                return new Result(Status.VERSION_MISMATCH, dv, worldBranch, currentBranch, marker);
            }
            return new Result(Status.DETECTED, dv, worldBranch, currentBranch, marker);
        } catch (IOException | RuntimeException e) {
            return Result.none();
        }
    }

    public static int readWorldDataVersion(Path worldDir) throws IOException {
        CompoundTag root = AtomicFileIo.readCompressedOrNull(worldDir.resolve("level.dat"));
        if (root == null) return 0;
        return root.getCompound("Data").getInt("DataVersion");
    }

    private static String findStrictFormatMarker(Path worldDir) throws IOException {
        CompoundTag root = AtomicFileIo.readCompressedOrNull(worldDir.resolve("level.dat"));
        if (root != null) {
            Set<String> modIds = new HashSet<>();
            readModListIds(root.getCompound("fml").getList("LoadingModList", Tag.TAG_COMPOUND), modIds);
            readModListIds(root.getCompound("neoforge").getList("LoadingModList", Tag.TAG_COMPOUND), modIds);
            if (modIds.contains("hbm") && modIds.contains("golemcore")) {
                return "level.dat mod list contains hbm + golemcore";
            }
        }

        Map<String, Path> dims = DimensionScanner.scanAll(worldDir);
        for (Path dimDir : dims.values()) {
            if (Files.isRegularFile(dimDir.resolve("data/ntmspace_solar_system.dat"))) {
                return "planetary saved data present";
            }
            Path radSidecar = dimDir.resolve("hbm_radiation");
            if (Files.isDirectory(radSidecar) && !DimensionScanner.regionFiles(radSidecar).isEmpty()) {
                return "radiation sidecar directory present";
            }
            if (Files.isRegularFile(com.hbm_m.worldimport.multiblock.SourceMultiblockIndexReader.indexPath(dimDir))) {
                return "multiblock core index file present";
            }
        }

        if (chunksContainSpecificMarker(dims)) {
            return "sampled chunk contains format-specific component keys";
        }
        return null;
    }

    private static void readModListIds(ListTag list, Set<String> out) {
        for (int i = 0; i < list.size(); i++) {
            String id = list.getCompound(i).getString("ModId");
            if (!id.isEmpty()) out.add(id);
        }
    }

    private static boolean chunksContainSpecificMarker(Map<String, Path> dims) throws IOException {
        List<Path> files = new ArrayList<>();
        for (Path dimDir : dims.values()) {
            files.addAll(DimensionScanner.regionFiles(dimDir.resolve("region")));
        }
        if (files.isEmpty()) return false;
        byte[][] needles = new byte[SPECIFIC_CHUNK_MARKERS.length][];
        for (int i = 0; i < SPECIFIC_CHUNK_MARKERS.length; i++) {
            needles[i] = SPECIFIC_CHUNK_MARKERS[i].getBytes(StandardCharsets.UTF_8);
        }
        int step = Math.max(1, files.size() / SAMPLE_FILES);
        for (int i = 0; i < files.size(); i += step) {
            if (fileContainsAny(files.get(i), needles)) return true;
        }
        return false;
    }

    private static boolean fileContainsAny(Path file, byte[][] needles) {
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            if (raf.length() < 4096) return false;
            byte[] header = new byte[4096];
            raf.readFully(header);
            List<Integer> offsets = new ArrayList<>();
            for (int i = 0; i < 1024; i++) {
                int entry = ((header[i * 4] & 0xFF) << 24)
                        | ((header[i * 4 + 1] & 0xFF) << 16)
                        | ((header[i * 4 + 2] & 0xFF) << 8)
                        | (header[i * 4 + 3] & 0xFF);
                if (entry != 0) offsets.add(entry >>> 8);
            }
            if (offsets.isEmpty()) return false;
            int step = Math.max(1, offsets.size() / SAMPLE_CHUNKS_PER_FILE);
            for (int i = 0; i < offsets.size(); i += step) {
                long start = (long) offsets.get(i) * 4096L;
                if (start + 5 > raf.length()) continue;
                raf.seek(start);
                int length = raf.readInt();
                int type = raf.readUnsignedByte();
                RegionFileVersion version = RegionFileVersion.fromId(type & 0x7F);
                if (version == null || (type & 0x80) != 0 || length < 1 || start + 4 + length > raf.length()) continue;
                byte[] buf = new byte[length - 1];
                raf.readFully(buf);
                try (InputStream in = version.wrap(new ByteArrayInputStream(buf))) {
                    byte[] data = in.readAllBytes();
                    for (byte[] needle : needles) {
                        if (containsBytes(data, needle)) return true;
                    }
                } catch (IOException | RuntimeException ignored) {
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return false;
    }

    private static boolean containsBytes(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return true;
        }
        return false;
    }
}

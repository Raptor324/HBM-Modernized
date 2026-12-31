package com.hbm_m.worldimport.engine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Persisted conversion lifecycle state at {@code data/hbm_m_import_state.dat}.
 * <p>Lifecycle: {@code files_running} -> {@code live_pending} -> {@code done}.
 * There is intentionally no {@code declined} state so cancelling the start prompt lets players retry later.
 */
public final class ImportState {

    public static final String FILE_RELATIVE = "data/hbm_m_import_state.dat";

    public enum Status {
        FILES_RUNNING("files_running"),
        LIVE_PENDING("live_pending"),
        DONE("done");

        public final String serialized;

        Status(String serialized) {
            this.serialized = serialized;
        }

        public static Status fromString(String raw) {
            for (Status s : values()) {
                if (s.serialized.equalsIgnoreCase(raw)) return s;
            }
            return FILES_RUNNING;
        }
    }

    private final Path file;
    private Status status;
    private int worldDataVersion;
    private long startedAt;
    private final Set<String> completedSteps = new LinkedHashSet<>();

    private ImportState(Path file, Status status, int worldDataVersion, long startedAt) {
        this.file = file;
        this.status = status;
        this.worldDataVersion = worldDataVersion;
        this.startedAt = startedAt;
    }

    public static Path pathFor(Path worldDir) {
        return worldDir.resolve(FILE_RELATIVE);
    }

    public static boolean exists(Path worldDir) {
        return Files.isRegularFile(pathFor(worldDir));
    }

    public static @Nullable ImportState read(Path worldDir) throws IOException {
        Path path = pathFor(worldDir);
        CompoundTag tag = AtomicFileIo.readCompressedOrNull(path);
        if (tag == null) return null;
        Status status = Status.fromString(tag.getString("status"));
        int dv = tag.getInt("worldDataVersion");
        long startedAt = tag.getLong("startedAt");
        ImportState state = new ImportState(path, status, dv, startedAt);
        ListTag steps = tag.getList("completedSteps", Tag.TAG_STRING);
        for (int i = 0; i < steps.size(); i++) {
            state.completedSteps.add(steps.getString(i));
        }
        return state;
    }

    public static ImportState create(Path worldDir, int worldDataVersion) {
        return new ImportState(pathFor(worldDir), Status.FILES_RUNNING, worldDataVersion, System.currentTimeMillis());
    }

    public Status status() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public int worldDataVersion() {
        return worldDataVersion;
    }

    public long startedAt() {
        return startedAt;
    }

    public boolean isStepDone(String stepId) {
        return completedSteps.contains(stepId);
    }

    public void markStepDone(String stepId) {
        completedSteps.add(stepId);
    }

    public void save() throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putString("status", status.serialized);
        tag.putInt("worldDataVersion", worldDataVersion);
        tag.putLong("startedAt", startedAt);
        ListTag steps = new ListTag();
        for (String step : completedSteps) {
            steps.add(StringTag.valueOf(step));
        }
        tag.put("completedSteps", steps);
        AtomicFileIo.writeCompressedAtomic(file, tag);
    }
}

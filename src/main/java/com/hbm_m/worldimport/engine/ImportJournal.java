package com.hbm_m.worldimport.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe idempotent journal of completed relative files per import step.
 * Stored atomically at {@code data/hbm_m_import_journal.txt}.
 */
public final class ImportJournal {

    public static final String FILE_RELATIVE = "data/hbm_m_import_journal.txt";

    private final Path worldDir;
    private final Path journalFile;
    private final Set<String> entries = ConcurrentHashMap.newKeySet();

    public ImportJournal(Path worldDir) throws IOException {
        this.worldDir = worldDir.toAbsolutePath().normalize();
        this.journalFile = this.worldDir.resolve(FILE_RELATIVE);
        if (Files.isRegularFile(journalFile)) {
            for (String line : Files.readAllLines(journalFile, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) entries.add(trimmed);
            }
        }
    }

    private String key(String stepId, Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        String rel = normalized.startsWith(worldDir)
                ? worldDir.relativize(normalized).toString().replace('\\', '/')
                : normalized.toString().replace('\\', '/');
        return stepId + "|" + rel;
    }

    public boolean isDone(String stepId, Path file) {
        return entries.contains(key(stepId, file));
    }

    public void markDone(String stepId, Path file) {
        entries.add(key(stepId, file));
    }

    public synchronized void flush() throws IOException {
        if (entries.isEmpty() && !Files.isRegularFile(journalFile)) return;
        StringBuilder sb = new StringBuilder(entries.size() * 48);
        for (String line : new TreeSet<>(entries)) {
            sb.append(line).append('\n');
        }
        AtomicFileIo.writeBytesAtomic(journalFile, sb.toString().getBytes(StandardCharsets.UTF_8));
    }
}

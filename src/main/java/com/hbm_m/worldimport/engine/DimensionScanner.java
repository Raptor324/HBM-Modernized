package com.hbm_m.worldimport.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Discovers all dimensions in a world folder: vanilla overworld/nether/end plus any modded
 * {@code dimensions/<namespace>/<path>} directories (such as space/planet dimensions).
 */
public final class DimensionScanner {

    private DimensionScanner() {}

    public static Map<String, Path> scanAll(Path worldDir) throws IOException {
        Map<String, Path> dims = new LinkedHashMap<>();
        dims.put("minecraft:overworld", worldDir);

        Path nether = worldDir.resolve("DIM-1");
        if (Files.isDirectory(nether)) dims.put("minecraft:the_nether", nether);

        Path end = worldDir.resolve("DIM1");
        if (Files.isDirectory(end)) dims.put("minecraft:the_end", end);

        Path dimensionsDir = worldDir.resolve("dimensions");
        if (Files.isDirectory(dimensionsDir)) {
            try (Stream<Path> namespaces = Files.list(dimensionsDir)) {
                List<Path> nsDirs = namespaces.filter(Files::isDirectory).sorted().toList();
                for (Path nsDir : nsDirs) {
                    String ns = nsDir.getFileName().toString();
                    try (Stream<Path> paths = Files.list(nsDir)) {
                        List<Path> dimDirs = paths.filter(Files::isDirectory).sorted().toList();
                        for (Path dimDir : dimDirs) {
                            String id = ns + ":" + dimDir.getFileName().toString();
                            dims.put(id, dimDir);
                        }
                    }
                }
            }
        }
        return dims;
    }

    public static List<Path> regionFiles(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> stream = Files.list(folder)) {
            return stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().matches("r\\.-?\\d+\\.-?\\d+\\.mca"))
                    .sorted()
                    .toList();
        }
    }
}

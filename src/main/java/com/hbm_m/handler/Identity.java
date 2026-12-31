package com.hbm_m.handler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ThreadLocalRandom;

import com.hbm_m.config.ConfigPaths;
import com.hbm_m.main.MainRegistry;

public final class Identity {
    private Identity() {}

    public static final int value = init(ConfigPaths.configRoot().resolve("identity"));

    private static int init(Path path) {
        try {
            if (Files.isRegularFile(path)) {
                return Math.max(0, Math.min(65535, Integer.parseInt(Files.readString(path).trim())));
            }
            Files.createDirectories(path.getParent());
            int id = ThreadLocalRandom.current().nextInt(65536);
            Files.writeString(path, Integer.toString(id));
            return id;
        } catch (IOException | NumberFormatException e) {
            MainRegistry.LOGGER.warn("Cannot load HBM identity at {}, using 666", path, e);
            return 666;
        }
    }
}

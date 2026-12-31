package com.hbm_m.worldimport.api;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Registry for {@link WorldImportExtension} instances. */
public final class WorldImportExtensions {

    private static final List<WorldImportExtension> EXTENSIONS = new CopyOnWriteArrayList<>();

    private WorldImportExtensions() {}

    public static void register(WorldImportExtension extension) {
        if (extension == null) return;
        for (WorldImportExtension existing : EXTENSIONS) {
            if (existing.id().equals(extension.id())) return;
        }
        EXTENSIONS.add(extension);
    }

    public static List<WorldImportExtension> all() {
        return EXTENSIONS;
    }
}

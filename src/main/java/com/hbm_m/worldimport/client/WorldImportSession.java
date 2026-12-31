package com.hbm_m.worldimport.client;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks one-shot re-entry bypass tokens when returning control to vanilla {@code WorldOpenFlows}. */
public final class WorldImportSession {

    private static final Set<String> BYPASS = ConcurrentHashMap.newKeySet();

    private WorldImportSession() {}

    public static void allowOnce(String levelName) {
        if (levelName != null) {
            BYPASS.add(levelName);
        }
    }

    public static boolean consumeBypass(String levelName) {
        return levelName != null && BYPASS.remove(levelName);
    }
}

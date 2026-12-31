package com.hbm_m.worldimport.table;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Simple {@code source_id -> target_id} mapping table loaded from TSV. */
public final class SimpleIdTable {

    private final Map<String, String> map = new LinkedHashMap<>();

    public static SimpleIdTable load(String resourcePath) {
        SimpleIdTable table = new SimpleIdTable();
        for (String[] row : TsvReader.read(resourcePath, 2)) {
            if (!row[0].isEmpty() && !row[1].isEmpty()) {
                table.put(row[0], row[1]);
            }
        }
        return table;
    }

    public void put(String sourceId, String targetId) {
        map.put(sourceId, targetId);
    }

    public @Nullable String get(String sourceId) {
        return map.get(sourceId);
    }

    public Map<String, String> all() {
        return Collections.unmodifiableMap(map);
    }
}

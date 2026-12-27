package com.hbm_m.worldimport.table;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Item mapping table ({@code source_id, target_id, mode}) loaded from TSV. */
public final class ItemMappingTable {

    public enum Mode {
        MAP,
        HOOK,
        PARK
    }

    public record Row(String sourceId, String targetId, Mode mode) {}

    private final Map<String, Row> rows = new LinkedHashMap<>();

    public static ItemMappingTable load(String resourcePath) {
        ItemMappingTable table = new ItemMappingTable();
        for (String[] r : TsvReader.read(resourcePath, 3)) {
            if (r[0].isEmpty()) continue;
            Mode mode;
            try {
                mode = r[2].isEmpty() ? Mode.MAP : Mode.valueOf(r[2].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                mode = Mode.PARK;
            }
            table.put(new Row(r[0], r[1], mode));
        }
        return table;
    }

    public void put(Row row) {
        rows.put(row.sourceId(), row);
    }

    public @Nullable Row get(String sourceId) {
        return rows.get(sourceId);
    }

    public @Nullable String targetOf(String sourceId) {
        Row row = rows.get(sourceId);
        return (row == null || row.mode() == Mode.PARK || row.targetId().isEmpty()) ? null : row.targetId();
    }

    public Map<String, Row> all() {
        return Collections.unmodifiableMap(rows);
    }
}

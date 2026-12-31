package com.hbm_m.worldimport.table;

import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure NBT block-state mapping table ({@code source_id, state_match, action, target_id, target_state}).
 * Unconvertible blocks resolve to {@link Action#PARK} with {@code minecraft:air} (never refund chests).
 */
public final class BlockMappingTable {

    public enum Action {
        MAP,
        CORE,
        CELL,
        AIR,
        PARK
    }

    public record Row(String sourceId, Map<String, String> match, Action action, String targetId, Map<String, String> targetState) {
        public boolean matches(CompoundTag properties) {
            for (Map.Entry<String, String> e : match.entrySet()) {
                if (!e.getValue().equals(properties.getString(e.getKey()))) return false;
            }
            return true;
        }
    }

    public record Result(Action action, CompoundTag state, String targetId) {}

    private static final CompoundTag AIR = stateEntry("minecraft:air", new CompoundTag());
    private final Map<String, List<Row>> rows = new LinkedHashMap<>();

    public static BlockMappingTable load(String resourcePath) {
        BlockMappingTable table = new BlockMappingTable();
        for (String[] r : TsvReader.read(resourcePath, 5)) {
            if (r[0].isEmpty()) continue;
            Action action;
            try {
                action = r[2].isEmpty() ? Action.MAP : Action.valueOf(r[2].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                action = Action.PARK;
            }
            table.add(new Row(r[0], parsePairs(r[1]), action, r[3], parsePairs(r[4])));
        }
        return table;
    }

    public void add(Row row) {
        rows.computeIfAbsent(row.sourceId(), k -> new ArrayList<>()).add(row);
    }

    public Map<String, List<Row>> rows() {
        return Collections.unmodifiableMap(rows);
    }

    public @Nullable Row find(String sourceId, CompoundTag properties) {
        List<Row> list = rows.get(sourceId);
        if (list == null) return null;
        for (Row row : list) {
            if (row.matches(properties)) return row;
        }
        return null;
    }

    public @Nullable String targetOf(String sourceId) {
        List<Row> list = rows.get(sourceId);
        if (list == null) return null;
        String fallback = null;
        for (Row row : list) {
            if ((row.action() == Action.MAP || row.action() == Action.CORE) && !row.targetId().isEmpty()) {
                // Scheduled ticks have no state. Prefer the controller over a conditional column section.
                if (row.match().isEmpty()) return row.targetId();
                if (fallback == null) fallback = row.targetId();
            }
        }
        return fallback;
    }

    public Result convert(CompoundTag entry) {
        String name = entry.getString("Name");
        CompoundTag props = entry.getCompound("Properties");
        Row row = find(name, props);
        // A proxy shares its controller's registry ID. Only the core may enqueue a rebuild.
        if (row != null && (row.action() == Action.MAP || row.action() == Action.CORE)
                && "true".equals(props.getString("cell"))) {
            return new Result(Action.CELL, AIR.copy(), "minecraft:air");
        }
        if (row == null) {
            return new Result(Action.PARK, AIR.copy(), "minecraft:air");
        }
        return switch (row.action()) {
            case MAP, CORE -> {
                if (row.targetId().isEmpty()) {
                    yield new Result(Action.PARK, AIR.copy(), "minecraft:air");
                }
                CompoundTag outProps = new CompoundTag();
                for (Map.Entry<String, String> e : row.targetState().entrySet()) {
                    String val = e.getValue();
                    if (val.startsWith("$")) {
                        String key = val.substring(1);
                        if (props.contains(key)) {
                            outProps.putString(e.getKey(), props.getString(key));
                        }
                    } else if (!val.isEmpty()) {
                        outProps.putString(e.getKey(), val);
                    }
                }
                yield new Result(row.action(), stateEntry(row.targetId(), outProps), row.targetId());
            }
            case CELL, AIR -> new Result(row.action(), AIR.copy(), "minecraft:air");
            case PARK -> {
                String filler = row.targetId().isEmpty() ? "minecraft:air" : row.targetId();
                yield new Result(Action.PARK, stateEntry(filler, new CompoundTag()), filler);
            }
        };
    }

    public static CompoundTag stateEntry(String blockId, CompoundTag properties) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", blockId);
        if (properties != null && !properties.isEmpty()) {
            entry.put("Properties", properties.copy());
        }
        return entry;
    }

    static Map<String, String> parsePairs(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text == null || text.isEmpty() || text.equals("*")) return out;
        for (String pair : text.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                out.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
            }
        }
        return out;
    }
}

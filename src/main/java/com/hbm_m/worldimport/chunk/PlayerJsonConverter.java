package com.hbm_m.worldimport.chunk;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.worldimport.engine.AtomicFileIo;
import com.hbm_m.worldimport.engine.ImportJournal;
import com.hbm_m.worldimport.engine.LeftoversStore;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.nbt.StringTag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Remaps {@code stats/*.json} and {@code advancements/*.json} keys cleanly, parking unmapped entries. */
public final class PlayerJsonConverter {

    private static final String STEP_STATS = "stats@1";
    private static final String STEP_ADV = "advancements@1";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private PlayerJsonConverter() {}

    public static void convertAll(Path worldDir, ImportTables tables, ImportJournal journal, LeftoversStore leftovers) throws IOException {
        convertStatsDir(worldDir.resolve("stats"), tables, journal, leftovers);
        convertAdvancementsDir(worldDir.resolve("advancements"), tables, journal, leftovers);
    }

    private static void convertStatsDir(Path dir, ImportTables tables, ImportJournal journal, LeftoversStore leftovers) throws IOException {
        if (!Files.isDirectory(dir)) return;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            if (journal.isDone(STEP_STATS, file)) continue;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            try {
                JsonObject root = JsonParser.parseString(text).getAsJsonObject();
                if (root.has("stats") && root.get("stats").isJsonObject()) {
                    JsonObject stats = root.getAsJsonObject("stats");
                    boolean changed = false;
                    for (Map.Entry<String, JsonElement> group : stats.entrySet()) {
                        if (!group.getValue().isJsonObject()) continue;
                        JsonObject obj = group.getValue().getAsJsonObject();
                        Map<String, Long> moved = new LinkedHashMap<>();
                        for (String key : List.copyOf(obj.keySet())) {
                            if (!ImportTables.isSourceId(key)) continue;
                            String target = switch (group.getKey()) {
                                case "minecraft:mined" -> tables.blocks.targetOf(key);
                                case "minecraft:killed", "minecraft:killed_by" -> tables.entities.get(key);
                                default -> tables.items.targetOf(key);
                            };
                            JsonElement val = obj.remove(key);
                            changed = true;
                            if (target == null || target.isEmpty() || !val.isJsonPrimitive() || !val.getAsJsonPrimitive().isNumber()) {
                                leftovers.park("stat", file.getFileName() + " " + group.getKey(), key, StringTag.valueOf(val.toString()));
                            } else {
                                moved.merge(target, val.getAsLong(), Long::sum);
                            }
                        }
                        for (Map.Entry<String, Long> e : moved.entrySet()) {
                            long prev = obj.has(e.getKey()) ? obj.get(e.getKey()).getAsLong() : 0L;
                            obj.addProperty(e.getKey(), prev + e.getValue());
                        }
                    }
                    if (changed) {
                        AtomicFileIo.writeBytesAtomic(file, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
                    }
                }
            } catch (RuntimeException e) {
                leftovers.park("player_file", "stats/" + file.getFileName(), "unreadable", StringTag.valueOf(text));
            }
            journal.markDone(STEP_STATS, file);
        }
    }

    private static void convertAdvancementsDir(Path dir, ImportTables tables, ImportJournal journal, LeftoversStore leftovers) throws IOException {
        if (!Files.isDirectory(dir)) return;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            if (journal.isDone(STEP_ADV, file)) continue;
            String text = Files.readString(file, StandardCharsets.UTF_8);
            try {
                JsonObject root = JsonParser.parseString(text).getAsJsonObject();
                JsonObject out = new JsonObject();
                boolean changed = false;
                for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                    String id = e.getKey();
                    if (!ImportTables.isSourceId(id)) {
                        out.add(id, e.getValue());
                        continue;
                    }
                    String target = tables.advancements.get(id);
                    changed = true;
                    if (target == null || target.isEmpty()) {
                        leftovers.park("advancement", "advancements/" + file.getFileName(), id, StringTag.valueOf(e.getValue().toString()));
                    } else {
                        out.add(target, e.getValue());
                    }
                }
                if (changed) {
                    AtomicFileIo.writeBytesAtomic(file, GSON.toJson(out).getBytes(StandardCharsets.UTF_8));
                }
            } catch (RuntimeException e) {
                leftovers.park("player_file", "advancements/" + file.getFileName(), "unreadable", StringTag.valueOf(text));
            }
            journal.markDone(STEP_ADV, file);
        }
    }
}

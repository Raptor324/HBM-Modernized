import com.google.gson.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

final class Mc26Items {
    private static final Pattern KEY = Pattern.compile("(item|block)\\.hbm_m\\.([a-z0-9_]+)");

    static void generate(Path generated, Path main, Path output, Set<String> dirty) throws IOException {
        Path assets = generated.resolve("assets/hbm_m");
        Path models = assets.resolve("models");
        Path fallback = main.resolve("assets/hbm_m/models");
        Path items = Files.createDirectories(output.resolve("assets/hbm_m/items"));
        var ids = new TreeMap<String, Boolean>();
        for (String key : read(assets.resolve("lang/en_us.json")).keySet()) {
            var match = KEY.matcher(key);
            if (match.matches()) ids.merge(match.group(2), match.group(1).equals("block"), Boolean::logicalOr);
        }
        if (dirty == null) {
            dirty = new TreeSet<>(ids.keySet());
            try (var existing = Files.list(items)) {
                existing.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                        .map(n -> n.substring(0, n.length() - 5)).forEach(dirty::add);
            }
        }
        for (String id : dirty) {
            Path target = items.resolve(id + ".json");
            if (!ids.containsKey(id)) {
                Files.deleteIfExists(target);
                continue;
            }
            String name = "item/" + id + ".json";
            Path file = models.resolve(name);
            if (!Files.exists(file)) file = fallback.resolve(name);
            JsonObject definition;
            if (Files.exists(file)) {
                String iconName = "item/" + id + "_icon.json";
                boolean icon = Files.exists(models.resolve(iconName)) || Files.exists(fallback.resolve(iconName));
                definition = convert("hbm_m:item/" + id, read(file), icon);
            } else {
                String block = "block/" + id + ".json";
                if (!ids.get(id) || !(Files.exists(models.resolve(block)) || Files.exists(fallback.resolve(block)))) {
                    Files.deleteIfExists(target);
                    continue;
                }
                definition = plain("hbm_m:block/" + id);
            }
            JsonObject wrapper = new JsonObject();
            wrapper.add("model", definition);
            String json = wrapper + "\n";
            if (!Files.exists(target) || !Files.readString(target).equals(json)) Files.writeString(target, json);
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static JsonObject typed(String type) {
        var obj = new JsonObject();
        obj.addProperty("type", type);
        return obj;
    }

    private static JsonObject plain(String model) {
        var obj = typed("minecraft:model");
        obj.addProperty("model", model);
        var tints = new JsonArray();
        for (int i = 0; i < 4; i++) {
            var tint = typed("hbm_m:legacy_color");
            tint.addProperty("index", i);
            tints.add(tint);
        }
        obj.add("tints", tints);
        return obj;
    }

    private static JsonObject convert(String model, JsonObject source, boolean hasIcon) {
        String parent = source.has("parent") ? source.get("parent").getAsString() : "";
        if (parent.equals("minecraft:builtin/entity") || parent.equals("builtin/entity")) {
            var special = typed("minecraft:special");
            special.addProperty("base", model);
            special.add("model", typed("hbm_m:legacy_bewlr"));
            if (hasIcon) {
                // A sibling <id>_icon model is a flat icon for GUI/fixed (a BEWLR there can recurse into itself).
                var icon = typed("minecraft:model");
                icon.addProperty("model", model + "_icon");
                var when = new JsonArray();
                when.add("gui");
                when.add("fixed");
                var entry = new JsonObject();
                entry.add("when", when);
                entry.add("model", icon);
                var cases = new JsonArray();
                cases.add(entry);
                var select = typed("minecraft:select");
                select.addProperty("property", "minecraft:display_context");
                select.add("cases", cases);
                select.add("fallback", special);
                return select;
            }
            return special;
        }
        var base = plain(model);
        if (!source.has("overrides")) return base;
        // Legacy item properties dispatch on the first HBM predicate, ignoring vanilla trim overrides.
        String property = null;
        var entries = new ArrayList<JsonObject>();
        for (var element : source.getAsJsonArray("overrides")) {
            var override = element.getAsJsonObject();
            var predicate = override.getAsJsonObject("predicate");
            String key = predicate.keySet().stream().filter(k -> k.startsWith("hbm_m:")).findFirst().orElse(null);
            if (key == null) continue;
            if (property == null) property = key;
            if (!property.equals(key)) continue;
            var entry = new JsonObject();
            entry.add("threshold", predicate.get(key));
            String ref = override.get("model").getAsString();
            entry.add("model", plain(ref.contains(":") ? ref : "minecraft:" + ref));
            entries.add(entry);
        }
        if (entries.isEmpty()) return base;
        entries.sort(Comparator.comparingDouble(e -> e.get("threshold").getAsDouble()));
        var dispatch = typed("minecraft:range_dispatch");
        dispatch.addProperty("property", "hbm_m:legacy");
        dispatch.addProperty("legacy_property", property);
        var array = new JsonArray();
        entries.forEach(array::add);
        dispatch.add("entries", array);
        dispatch.add("fallback", base);
        return dispatch;
    }
}

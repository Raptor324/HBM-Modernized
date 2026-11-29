import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Erzeugt die Worldgen-Daten fuer Minecraft 26.x (src/mc26/resources) aus den 1.20/1.21-Dateien.
 *
 * <ul>
 *   <li>{@code worldgen/configured_feature/X} -> {@code worldgen/feature/X}: Konfiguration inline statt unter
 *       {@code config}; Blockzustaende {@code {Name, Properties}} -> {@code "id"} bzw. {@code {id, properties}};
 *       {@code simple_state_provider} -> nackter Zustand.</li>
 *   <li>{@code minecraft:random_patch} gibt es nicht mehr: das innere Feature wird zum Feature, die Versuche/Streuung
 *       werden Platzierungen ({@code count}, {@code offset} mit Trapez wie {@code nextInt(s+1) - nextInt(s+1)}) am
 *       {@code placed_feature}.</li>
 *   <li>{@code worldgen/placed_feature/X} wird sonst unveraendert uebernommen.</li>
 *   <li>{@code forge/biome_modifier/X} -> {@code neoforge/biome_modifier/X} ({@code forge:} -> {@code neoforge:},
 *       Biom-Tags {@code #forge:} -> {@code #c:}, Spawns {@code {type, count, weight}} als Liste).</li>
 *   <li>{@code worldgen/processor_list/X}: Blockzustaende wie oben.</li>
 *   <li>{@code worldgen/biome/X} (Kraterbiome, Niemandsland): Himmel/Nebel/Partikel/Stimmung/Spawns als
 *       Umgebungsattribute, Farben als {@code #rrggbb}, Carver als Liste.</li>
 * </ul>
 *
 * Aufruf aus dem Projektordner (Gson aus dem Gradle-Cache):
 * <pre>
 *   java -cp "$(find ~/.gradle/caches/modules-2 -name 'gson-2.*.jar' | head -1)" scripts/GenMc26WorldgenData.java
 * </pre>
 */
public final class GenMc26WorldgenData {

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private static final Path ROOT = Path.of(".").toAbsolutePath().normalize();
	private static final Path GEN = ROOT.resolve("src/generated/resources/data/hbm_m");
	private static final Path MAIN = ROOT.resolve("src/main/resources/data/hbm_m");
	private static final Path OUT = ROOT.resolve("src/mc26/resources/data/hbm_m");

	/** random_patch-Features: Name -> alte Konfiguration (fuer die Platzierung). */
	private static final Map<String, JsonObject> PATCHES = new HashMap<>();

	public static void main(String[] args) throws IOException {
		int features = 0, placed = 0, modifiers = 0, biomes = 0;

		for (Path f : list(GEN.resolve("worldgen/configured_feature"))) {
			String name = baseName(f);
			JsonObject old = read(f);
			JsonObject feature;
			if ("minecraft:random_patch".equals(old.get("type").getAsString())) {
				JsonObject cfg = old.getAsJsonObject("config");
				PATCHES.put(name, cfg);
				feature = convertFeature(cfg.getAsJsonObject("feature").getAsJsonObject("feature"));
			} else {
				feature = convertFeature(old);
			}
			write(OUT.resolve("worldgen/feature/" + name + ".json"), feature);
			features++;
		}

		for (Path f : list(GEN.resolve("worldgen/placed_feature"))) {
			JsonObject old = read(f);
			String featureId = old.get("feature").getAsString();
			String featureName = featureId.substring(featureId.indexOf(':') + 1);
			JsonObject patch = featureId.startsWith("hbm_m:") ? PATCHES.get(featureName) : null;
			if (patch != null) {
				JsonArray placement = old.getAsJsonArray("placement").deepCopy();
				int tries = patch.has("tries") ? patch.get("tries").getAsInt() : 128;
				int xz = patch.has("xz_spread") ? patch.get("xz_spread").getAsInt() : 7;
				int y = patch.has("y_spread") ? patch.get("y_spread").getAsInt() : 3;
				if (tries != 1) {
					JsonObject count = new JsonObject();
					count.addProperty("type", "minecraft:count");
					count.addProperty("count", tries);
					placement.add(count);
				}
				JsonObject offset = new JsonObject();
				offset.addProperty("type", "minecraft:offset");
				offset.add("x", spread(xz));
				offset.add("y", spread(y));
				offset.add("z", spread(xz));
				placement.add(offset);
				placement.addAll(convert(patch.getAsJsonObject("feature").getAsJsonArray("placement")).getAsJsonArray());
				old.add("placement", placement);
			}
			write(OUT.resolve("worldgen/placed_feature/" + baseName(f) + ".json"), old);
			placed++;
		}

		for (Path f : list(GEN.resolve("forge/biome_modifier"))) {
			write(OUT.resolve("neoforge/biome_modifier/" + baseName(f) + ".json"), convertModifier(read(f)));
			modifiers++;
		}

		for (Path f : list(MAIN.resolve("worldgen/biome"))) {
			write(OUT.resolve("worldgen/biome/" + baseName(f) + ".json"), convertBiome(read(f)));
			biomes++;
		}

		int processors = 0;
		for (Path f : list(MAIN.resolve("worldgen/processor_list"))) {
			write(OUT.resolve("worldgen/processor_list/" + baseName(f) + ".json"), convert(read(f)));
			processors++;
		}

		System.out.printf("features %d, placed %d, biome_modifier %d, biome %d, processor_list %d -> %s%n",
				features, placed, modifiers, biomes, processors, OUT);
	}

	// ----- Features -----

	/** {@code {type, config: {...}}} -> {@code {type, ...}}, rekursiv fuer verschachtelte Features. */
	private static JsonObject convertFeature(JsonObject old) {
		JsonObject out = new JsonObject();
		out.add("type", old.get("type"));
		if (old.has("config")) {
			for (Map.Entry<String, JsonElement> e : old.getAsJsonObject("config").entrySet()) {
				out.add(e.getKey(), convert(e.getValue()));
			}
		}
		return out;
	}

	/** Blockzustaende und Zustandsanbieter ins 26er-Format, sonst rekursiv kopieren. */
	private static JsonElement convert(JsonElement e) {
		if (e.isJsonArray()) {
			JsonArray out = new JsonArray();
			for (JsonElement x : e.getAsJsonArray()) out.add(convert(x));
			return out;
		}
		if (!e.isJsonObject()) return e;
		JsonObject o = e.getAsJsonObject();
		if (o.has("Name") && o.get("Name").isJsonPrimitive() && (o.size() == 1 || (o.size() == 2 && o.has("Properties")))) {
			if (!o.has("Properties") || o.getAsJsonObject("Properties").size() == 0) return o.get("Name");
			JsonObject state = new JsonObject();
			state.add("id", o.get("Name"));
			state.add("properties", o.get("Properties"));
			return state;
		}
		if (o.has("type") && "minecraft:simple_state_provider".equals(o.get("type").getAsString()) && o.has("state")) {
			return convert(o.get("state"));
		}
		if (o.has("type") && o.has("config") && o.size() == 2 && o.get("config").isJsonObject()) {
			return convertFeature(o);
		}
		JsonObject out = new JsonObject();
		for (Map.Entry<String, JsonElement> x : o.entrySet()) out.add(x.getKey(), convert(x.getValue()));
		return out;
	}

	/** Streuung wie {@code nextInt(s + 1) - nextInt(s + 1)}: Dreieck von -s bis s. */
	private static JsonElement spread(int s) {
		if (s <= 0) return new JsonPrimitive(0);
		JsonObject t = new JsonObject();
		t.addProperty("type", "minecraft:trapezoid");
		t.addProperty("max", s);
		t.addProperty("min", -s);
		t.addProperty("plateau", 0);
		return t;
	}

	// ----- Biome-Modifier -----

	private static JsonObject convertModifier(JsonObject old) {
		JsonObject out = new JsonObject();
		for (Map.Entry<String, JsonElement> e : old.entrySet()) {
			JsonElement v = e.getValue();
			switch (e.getKey()) {
				case "type" -> v = new JsonPrimitive(v.getAsString().replaceFirst("^forge:", "neoforge:"));
				case "biomes" -> v = biomeTags(v);
				case "spawners" -> {
					JsonArray list = new JsonArray();
					if (v.isJsonArray()) v.getAsJsonArray().forEach(s -> list.add(spawn(s.getAsJsonObject())));
					else list.add(spawn(v.getAsJsonObject()));
					v = list;
				}
				default -> { }
			}
			out.add(e.getKey(), v);
		}
		return out;
	}

	private static JsonElement biomeTags(JsonElement v) {
		if (v.isJsonPrimitive()) return new JsonPrimitive(v.getAsString().replaceFirst("^#forge:", "#c:"));
		if (v.isJsonArray()) {
			JsonArray out = new JsonArray();
			v.getAsJsonArray().forEach(x -> out.add(biomeTags(x)));
			return out;
		}
		return v;
	}

	/** {@code {type, weight, minCount, maxCount}} -> {@code {type, count, weight}}. */
	private static JsonObject spawn(JsonObject old) {
		JsonObject out = new JsonObject();
		out.add("type", old.get("type"));
		int min = old.has("minCount") ? old.get("minCount").getAsInt() : 1;
		int max = old.has("maxCount") ? old.get("maxCount").getAsInt() : min;
		if (min == max) {
			out.addProperty("count", min);
		} else {
			JsonObject count = new JsonObject();
			count.addProperty("type", "minecraft:uniform");
			count.addProperty("max_inclusive", max);
			count.addProperty("min_inclusive", min);
			out.add("count", count);
		}
		out.add("weight", old.get("weight"));
		return out;
	}

	// ----- Biome -----

	private static JsonObject convertBiome(JsonObject old) {
		JsonObject attributes = new JsonObject();
		JsonObject effects = new JsonObject();
		JsonObject oldEffects = old.has("effects") ? old.getAsJsonObject("effects") : new JsonObject();
		for (Map.Entry<String, JsonElement> e : oldEffects.entrySet()) {
			JsonElement v = e.getValue();
			switch (e.getKey()) {
				case "sky_color" -> attributes.add("minecraft:visual/sky_color", hex(v));
				case "fog_color" -> attributes.add("minecraft:visual/fog_color", hex(v));
				case "water_fog_color" -> attributes.add("minecraft:visual/water_fog_color", hex(v));
				case "water_color", "foliage_color", "grass_color", "dry_foliage_color" -> effects.add(e.getKey(), hex(v));
				case "grass_color_modifier" -> effects.add(e.getKey(), v);
				case "particle" -> {
					JsonObject p = v.getAsJsonObject();
					JsonObject particle = new JsonObject();
					particle.add("particle", p.get("options"));
					particle.add("probability", p.get("probability"));
					JsonArray list = new JsonArray();
					list.add(particle);
					JsonObject attr = new JsonObject();
					attr.add("argument", list);
					attr.addProperty("modifier", "append");
					attributes.add("minecraft:visual/ambient_particles", attr);
				}
				case "mood_sound" -> {
					JsonObject sounds = new JsonObject();
					sounds.add("mood", v);
					attributes.add("minecraft:audio/ambient_sounds", sounds);
				}
				default -> System.out.println("  Biom-Effekt ohne 26er-Gegenstueck uebersprungen: " + e.getKey());
			}
		}
		if (old.has("spawners")) {
			JsonObject byCategory = new JsonObject();
			for (Map.Entry<String, JsonElement> e : old.getAsJsonObject("spawners").entrySet()) {
				JsonArray list = new JsonArray();
				e.getValue().getAsJsonArray().forEach(s -> list.add(spawn(s.getAsJsonObject())));
				byCategory.add(e.getKey(), list);
			}
			JsonObject argument = new JsonObject();
			argument.add("spawn_costs", old.has("spawn_costs") ? old.get("spawn_costs") : new JsonObject());
			argument.add("spawns_by_category", byCategory);
			JsonObject attr = new JsonObject();
			attr.add("argument", argument);
			attr.addProperty("modifier", "overlay");
			attributes.add("minecraft:gameplay/natural_mob_spawns", attr);
		}
		if (old.has("creature_spawn_probability")) {
			attributes.add("minecraft:gameplay/creature_world_gen_spawn_probability", old.get("creature_spawn_probability"));
		}

		JsonObject out = new JsonObject();
		out.add("attributes", attributes);
		JsonElement carvers = old.get("carvers");
		if (carvers != null && carvers.isJsonObject()) {
			JsonArray list = new JsonArray();
			for (Map.Entry<String, JsonElement> stage : carvers.getAsJsonObject().entrySet()) list.addAll(stage.getValue().getAsJsonArray());
			carvers = list;
		}
		out.add("carvers", carvers != null ? carvers : new JsonArray());
		out.add("downfall", old.get("downfall"));
		out.add("effects", effects);
		out.add("features", old.get("features"));
		out.add("has_precipitation", old.get("has_precipitation"));
		out.add("temperature", old.get("temperature"));
		if (old.has("temperature_modifier")) out.add("temperature_modifier", old.get("temperature_modifier"));
		return out;
	}

	private static JsonElement hex(JsonElement v) {
		if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) return v;
		return new JsonPrimitive(String.format("#%06x", v.getAsInt() & 0xFFFFFF));
	}

	// ----- Dateien -----

	private static List<Path> list(Path dir) throws IOException {
		if (!Files.isDirectory(dir)) return List.of();
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.toString().endsWith(".json")).sorted().toList();
		}
	}

	private static String baseName(Path f) {
		String n = f.getFileName().toString();
		return n.substring(0, n.length() - ".json".length());
	}

	private static JsonObject read(Path f) throws IOException {
		try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
			return GSON.fromJson(r, JsonObject.class);
		}
	}

	private static void write(Path f, JsonElement json) throws IOException {
		Files.createDirectories(f.getParent());
		try (Writer w = Files.newBufferedWriter(f, StandardCharsets.UTF_8)) {
			GSON.toJson(json, w);
			w.write('\n');
		}
	}
}

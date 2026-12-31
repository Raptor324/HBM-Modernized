package com.hbm_m.worldimport.engine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Preflight before rewriting chunks. A namespace rename keeps entities and POIs with terrain. */
public final class SpaceImportPlan {
    public static final String FILE = "data/hbm_m_import_space.json";
    private static final Set<String> DESTINATIONS = Set.of("mun", "duna", "ike", "eve", "dres",
            "moho", "minmus", "laythe", "orbit", "tekto", "thatmo");

    private SpaceImportPlan() {}

    private static final String PENDING = "data/hbm_m_space_pending.dat";
    private static final String SOLAR = "data/space_m_solar_system.dat";

    public static boolean enabled() {
        return ImportIoCompat.isModLoaded("space_m");
    }

    private static CompoundTag readData(Path file) throws IOException {
        CompoundTag root = AtomicFileIo.readCompressedOrNull(file);
        if (root == null) throw new IOException("Missing saved data " + file);
        return root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
    }

    private static CompoundTag solar(Path folder) throws IOException {
        CompoundTag out = new CompoundTag();
        Path system = folder.resolve("data/ntmspace_solar_system.dat");
        Path stations = folder.resolve("data/ntmspace_stations.dat");
        CompoundTag legacy = Files.exists(system) ? readData(system) : new CompoundTag();
        CompoundTag bodies = legacy.getCompound("bodies");
        for (String name : bodies.getAllKeys()) {
            CompoundTag body = bodies.getCompound(name).copy();
            if (body.contains("water") && !body.getCompound("water").contains("fluid")) {
                body.getCompound("water").putString("fluid", switch (name) {
                    case "tekto" -> "space_m:ccl";
                    case "eve" -> "hbm_m:mercury";
                    default -> "hbm_m:water";
                });
            }
            SpaceDataConverter.rewrite(body);
            out.put("b_" + name, body);
        }
        ListTag records = new ListTag();
        HashSet<Long> occupied = new HashSet<>();
        for (CompoundTag file : List.of(legacy, Files.exists(stations) ? readData(stations) : new CompoundTag())) {
            ListTag list = file.getList("stations", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag station = list.getCompound(i).copy();
                long key = ((long) station.getInt("x") << 32) | (station.getInt("z") & 0xffffffffL);
                if (!occupied.add(key)) throw new IOException("Duplicate station at " + key);
                int state = station.contains("state", Tag.TAG_STRING)
                        ? List.of("ORBIT","LEAVING","TRANSFER","ARRIVING").indexOf(station.getString("state"))
                        : station.getInt("state");
                if (state < 0 || state > 3) throw new IOException("Unknown orbital station state");
                station.putInt("state", state);
                records.add(station);
            }
        }
        out.put("stations", records);
        return out;
    }

    public static void migrate(Path world, Map<String, Path> dims) throws IOException {
        if (!enabled()) {
            if (Files.exists(world.resolve(PENDING))) throw new IOException("Resume with the Space addon installed");
            stage(world, dims);
            return;
        }
        Path source = world.resolve("dimensions/ntmspace");
        Path target = world.resolve("dimensions/space_m");
        Path pending = world.resolve(PENDING);
        Path output = world.resolve(SOLAR);
        if (!Files.exists(pending)) {
            stage(world, dims);
            if (!Files.exists(source) && !Files.exists(world.resolve("data/ntmspace_stations.dat"))
                    && !Files.exists(world.resolve("data/ntmspace_solar_system.dat"))) return;
            if (Files.exists(target) || Files.exists(output)) throw new IOException("Space destination already exists");
            for (String dim : dims.keySet()) {
                if (dim.startsWith("ntmspace:") && !DESTINATIONS.contains(dim.substring(9)))
                    throw new IOException("Unsupported dimension " + dim);
            }
            CompoundTag record = new CompoundTag();
            record.put("data", solar(world));
            record.putInt("DataVersion", ImportIoCompat.currentDataVersion());
            AtomicFileIo.writeCompressedAtomic(pending, record);
        }
        CompoundTag record = AtomicFileIo.readCompressedOrNull(pending);
        if (record == null) throw new IOException("Invalid Space migration journal");
        if (Files.exists(source)) {
            if (Files.exists(target) || Files.isSymbolicLink(source)) throw new IOException("Space directory conflict");
            Files.move(source, target);
        }
        if (!Files.exists(output)) AtomicFileIo.writeCompressedAtomic(output, record);
        else if (!record.equals(AtomicFileIo.readCompressedOrNull(output))) throw new IOException("Space data conflict");
        Path level = world.resolve("level.dat");
        CompoundTag root = AtomicFileIo.readCompressedOrNull(level);
        if (root == null) throw new IOException("Missing level.dat");
        CompoundTag data = root.getCompound("Data");
        // The addon supplies its own generator codecs from its dimension definitions.
        CompoundTag settings = data.getCompound("WorldGenSettings").getCompound("dimensions");
        for (String name : DESTINATIONS) settings.remove("ntmspace:" + name);
        SpaceDataConverter.rewrite(data);
        AtomicFileIo.writeCompressedAtomic(level, root);
    }

    public static void finish(Path world) throws IOException {
        if (!enabled() || !Files.exists(world.resolve(PENDING))) return;
        Path file = world.resolve(FILE);
        if (Files.exists(file)) {
            JsonObject report = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            report.addProperty("status", "converted");
            AtomicFileIo.writeBytesAtomic(file, new GsonBuilder().setPrettyPrinting().create().toJson(report)
                    .getBytes(StandardCharsets.UTF_8));
        }
        Files.deleteIfExists(world.resolve(PENDING));
    }

    public static void stage(Path world, Map<String, Path> dimensions) throws IOException {
        JsonArray moves = new JsonArray();
        JsonArray systems = new JsonArray();
        for (var entry : dimensions.entrySet()) {
            String id = entry.getKey();
            Path folder = entry.getValue();
            Path solar = folder.resolve("data/ntmspace_solar_system.dat");
            if (Files.isRegularFile(solar)) {
                CompoundTag root;
                try {
                    root = AtomicFileIo.readCompressedOrNull(solar);
                } catch (IOException unreadable) {
                    root = null;
                }
                JsonObject system = new JsonObject();
                system.addProperty("dimension", id);
                system.addProperty("targetExists", Files.exists(folder.resolve("data/space_m_solar_system.dat")));
                if (root != null) {
                    CompoundTag data = root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
                    JsonArray bodies = new JsonArray();
                    data.getCompound("bodies").getAllKeys().stream().sorted().forEach(bodies::add);
                    system.add("bodies", bodies);
                    Path stationFile = folder.resolve("data/ntmspace_stations.dat");
                    int count = data.getList("stations", Tag.TAG_COMPOUND).size();
                    if (Files.isRegularFile(stationFile)) count += readData(stationFile).getList("stations", Tag.TAG_COMPOUND).size();
                    system.addProperty("stations", count);
                } else {
                    system.addProperty("unreadable", true);
                }
                systems.add(system);
            }
            if (!id.startsWith("ntmspace:")) continue;
            String name = id.substring("ntmspace:".length());
            JsonObject move = new JsonObject();
            move.addProperty("source", id);
            if (DESTINATIONS.contains(name)) {
                move.addProperty("target", "space_m:" + name);
                move.addProperty("targetExists", dimensions.containsKey("space_m:" + name));
            }
            for (String kind : new String[]{"region", "entities", "poi"}) {
                move.addProperty(kind, DimensionScanner.regionFiles(folder.resolve(kind)).size());
            }
            moves.add(move);
        }
        if (moves.size() == 0 && systems.size() == 0) return;
        JsonObject plan = new JsonObject();
        plan.addProperty("schema", 1);
        plan.addProperty("status", "planned");
        plan.addProperty("addonLoaded", ImportIoCompat.isModLoaded("space_m"));
        plan.add("dimensions", moves);
        plan.add("systems", systems);
        String json = new GsonBuilder().setPrettyPrinting().create().toJson(plan);
        AtomicFileIo.writeBytesAtomic(world.resolve(FILE), json.getBytes(StandardCharsets.UTF_8));
    }
}

package com.hbm_m.worldimport.engine;

import com.hbm_m.worldimport.item.ItemStackConverter;
import com.hbm_m.worldimport.table.BlockMappingTable;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** NBT adapter for the optional addon. Keep the importer loadable without addon classes. */
public final class SpaceDataConverter {
    private static final String OLD = "ntmspace:";
    private static final String NEW = "space_m:";
    // Ordinals in the destination navigation drive, independent of dimension registration order.
    private static final List<String> BODIES = List.of("orbit", "kerbin", "mun", "minmus", "duna", "moho",
            "dres", "eve", "ike", "laythe", "tekto");
    private static final List<String> STATES = List.of("AWAITING", "LAUNCHING", "LANDING", "LANDED",
            "TIPPING", "DOCKING", "UNDOCKING", "NEEDSFUEL", "TRANSFER");

    private SpaceDataConverter() {}

    public static boolean source(String id) {
        return id.startsWith(OLD) && SpaceImportPlan.enabled();
    }

    private static String remap(String id) {
        if (!id.startsWith(OLD)) return id;
        String path = id.substring(OLD.length());
        return switch (path) {
            case "earthair" -> "hbm_m:air";
            case "nitrogen" -> "hbm_m:nitrogen";
            case "entity_bfa" -> NEW + "entity_ntm_bfa";
            case "entity_antimatter" -> NEW + "balefire_antimatter";
            default -> NEW + path;
        };
    }

    public static BlockMappingTable.Result block(CompoundTag old, String dimension) {
        CompoundTag props = old.getCompound("Properties").copy();
        if ("true".equals(props.getString("cell"))) return air(BlockMappingTable.Action.CELL);
        props.remove("cell");
        String id = remap(old.getString("Name"));
        String variant = props.getString("type");
        if (!variant.isEmpty() && hasBlock(id + "_" + variant)) {
            id += "_" + variant;
            props.remove("type");
        }
        String body = props.getString("body");
        if (body.isEmpty() && dimension.startsWith(NEW)) body = dimension.substring(NEW.length());
        if (!body.isEmpty() && hasBlock(id + "_" + body)) {
            id += "_" + body;
            props.remove("body");
        }
        if (!hasBlock(id)) {
            String core = "hbm_m:" + id.substring(id.indexOf(':') + 1);
            if (!hasBlock(core)) return air(BlockMappingTable.Action.PARK);
            id = core;
        }
        CompoundTag result = new CompoundTag();
        result.putString("Name", id);
        if (!props.isEmpty()) result.put("Properties", props);
        return new BlockMappingTable.Result(BlockMappingTable.Action.MAP, result, id);
    }

    private static boolean hasBlock(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        return id != null && BuiltInRegistries.BLOCK.containsKey(id);
    }

    private static BlockMappingTable.Result air(BlockMappingTable.Action action) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", "minecraft:air");
        return new BlockMappingTable.Result(action, state, "minecraft:air");
    }

    private record Machine(String type, int slots) {}

    private static Machine machine(String id) {
        return switch (id) {
            case "air_scrubber" -> new Machine("air_scrubber", 0);
            case "air_vent" -> new Machine("air_vent", 0);
            case "algae_film" -> new Machine("algae_film", 0);
            case "atmosphere_editor" -> new Machine("atmosphere_editor", 0);
            case "bobblehead" -> new Machine("fork_trinket", 0);
            case "combat_drop" -> new Machine("combat_drop_pod", 0);
            case "dish_control" -> new Machine("dish_control", 0);
            case "dyson_converter_anatmogenesis" -> new Machine("dyson_converter_anatmogenesis", 0);
            case "dyson_converter_he" -> new Machine("dyson_converter_he", 0);
            case "dyson_converter_tu" -> new Machine("dyson_converter_tu", 0);
            case "dyson_launcher" -> new Machine("dyson_launcher", 2);
            case "dyson_receiver" -> new Machine("dyson_receiver", 1);
            case "gas_dock" -> new Machine("gas_dock", 0);
            case "geysir_chloric" -> new Machine("dcm", 0);
            case "geysir_electric" -> new Machine("electric_volcano", 0);
            case "hydrobay" -> new Machine("hydrobay", 6);
            case "launch_pad_rocket" -> new Machine("launchpad_rocket", 5);
            case "machine_alkylation" -> new Machine("alkylation", 11);
            case "machine_atmo_emitter" -> new Machine("atmo_emitter", 0);
            case "machine_atmo_tower" -> new Machine("atmospheric_tower", 0);
            case "machine_atmo_vent" -> new Machine("atmospheric_vent", 0);
            case "machine_cryo_distill" -> new Machine("cryogenic_distillator", 11);
            case "machine_drive_processor" -> new Machine("drive_processor", 4);
            case "machine_htr3" -> new Machine("machine_htr3", 0);
            case "machine_htrf4neo" -> new Machine("machine_htrneo", 0);
            case "machine_magma" -> new Machine("magma", 0);
            case "machine_milk_reformer" -> new Machine("milk_reformer", 11);
            case "machine_radiator" -> new Machine("radiator", 0);
            case "machine_rocket_assembly" -> new Machine("rocket_assembly", 27);
            case "machine_solar" -> new Machine("solarpanel", 0);
            case "machine_stardar" -> new Machine("stardar", 1);
            case "machine_vacuum_circuit" -> new Machine("vacuum_circuit", 8);
            case "machine_xenon_thruster" -> new Machine("xenon_thruster", 0);
            case "nuke_antimatter" -> new Machine("nuke_antimatter", 0);
            case "orbital_station" -> new Machine("orbital_station", 16);
            case "orbital_station_computer" -> new Machine("orbital_station_computer", 1);
            case "orbital_station_launcher" -> new Machine("orbital_station_launcher", 29);
            case "orrery" -> new Machine("orrery", 0);
            case "plushie" -> new Machine("fork_trinket", 0);
            case "propulsion_creative" -> new Machine("propulsion_creative", 0);
            case "transporter_rocket" -> new Machine("transporter_rocket", 22);
            case "war_controller" -> new Machine("war", 4);
            default -> null;
        };
    }

    public static boolean machine(CompoundTag be, ImportTables tables, ListTag leftovers, String where) {
        String id = be.getString("id");
        Machine spec = machine(id.substring(OLD.length()));
        if (spec == null) return false;
        be.putString("id", NEW + spec.type);
        if (be.contains("power")) be.putLong("energy", be.getLong("power"));
        if (be.contains("spire")) be.putInt("prevHeight", be.getInt("spire"));
        CompoundTag inventory = be.getCompound("inventory");
        if (spec.slots > 0) {
            inventory.putInt("Size", spec.slots);
            ListTag items = inventory.getList("Items", Tag.TAG_COMPOUND);
            ItemStackConverter.convertStackListInPlace(items, tables, where, leftovers);
            be.put("inventory", inventory);
        }
        for (String key : new ArrayList<>(be.getAllKeys())) {
            if (!key.endsWith("_type")) continue;
            String from = key.substring(0, key.length() - 5);
            if (!be.contains(from + "_max")) continue;
            String to = switch (spec.type + "/" + from) {
                case "radiator/input" -> "steam";
                case "radiator/output" -> "water";
                case "machine_htrneo/t0" -> "coolantCold";
                case "machine_htrneo/t1" -> "coolantHot";
                default -> from;
            };
            String type = be.getString(key);
            String fluid = type.equals("minecraft:empty") ? "hbm_m:none"
                    : type.startsWith(OLD) ? remap(type) : tables.mapFluid(type);
            int amount = ImportIoCompat.getInt(be, from);
            CompoundTag tank = new CompoundTag();
            tank.putString("ConformedFluid", fluid);
            tank.putInt("TankCapacity", be.getInt(from + "_max"));
            tank.putShort("Pressure", be.getShort(from + "_p"));
            //? if >= 1.21.1 {
            /*if (amount > 0) {
                CompoundTag stack = new CompoundTag();
                stack.putString("id", fluid);
                stack.putInt("amount", amount);
                tank.put("Fluid", stack);
            }
            *///?} else {
            tank.putString("FluidName", fluid);
            tank.putInt("Amount", amount);
            //?}
            be.put(to, tank);
        }
        rewrite(be);
        return true;
    }

    private static void rocket(CompoundTag tag) {
        ListTag stages = tag.getList("stages", Tag.TAG_COMPOUND);
        for (int i = 0; i < stages.size(); i++) {
            CompoundTag stage = stages.getCompound(i);
            stage.putInt("fc", Math.max(1, stage.contains("fc") ? stage.getInt("fc") : stage.getInt("fuselageCount")));
            stage.putInt("tc", Math.max(1, stage.contains("tc") ? stage.getInt("tc") : stage.getInt("thrusterCount")));
            for (String key : List.of("fins", "fuselage", "thruster")) {
                String part = stage.getString(key);
                if (part.startsWith("hbm:")) stage.putString(key, "hbm_m:" + part.substring(4));
            }
        }
    }

    private static void drive(CompoundTag item, int body) {
        boolean modern = item.contains("count") || item.contains("components");
        CompoundTag container = item.getCompound(modern ? "components" : "tag");
        CompoundTag custom = modern ? container.getCompound("minecraft:custom_data") : container;
        CompoundTag data = container.getCompound(OLD + "drive");
        for (String key : data.getAllKeys()) {
            String name = switch (key) {
                case "processed" -> "Processed";
                case "station_name" -> "stationName";
                case "station_body" -> "sDim";
                case "station_launched" -> "sHas";
                default -> key;
            };
            custom.put(name, data.get(key).copy());
        }
        custom.putInt("body", body);
        container.remove(OLD + "drive");
        if (modern) container.put("minecraft:custom_data", custom);
        item.put(modern ? "components" : "tag", container);
        item.putString("id", NEW + "hard_drive_full");
    }

    private static void stack(CompoundTag item) {
        CompoundTag extras = item.getCompound("tag");
        CompoundTag components = item.getCompound("components");
        if (components.contains(OLD + "rocket")) {
            extras = components.getCompound("minecraft:custom_data");
            extras.merge(components.getCompound(OLD + "rocket"));
            extras.putBoolean("hasFuel", components.getBoolean(OLD + "rocket_fuelled"));
            components.remove(OLD + "rocket");
            components.remove(OLD + "rocket_fuelled");
            components.put("minecraft:custom_data", extras);
        } else if (extras.contains(OLD + "rocket")) {
            extras.merge(extras.getCompound(OLD + "rocket"));
            extras.putBoolean("hasFuel", extras.getBoolean(OLD + "rocket_fuelled"));
            extras.remove(OLD + "rocket");
            extras.remove(OLD + "rocket_fuelled");
        }
    }

    /** Walk compounds and lists including passengers, spawn points, held stacks and biome palettes. */
    public static boolean rewrite(Tag tag) {
        boolean changed = false;
        if (tag instanceof CompoundTag c) {
            String id = c.getString("id");
            if (id.startsWith(OLD + "hard_drive_full_")) {
                int body = BODIES.indexOf(id.substring((OLD + "hard_drive_full_").length()));
                if (body >= 0) {
                    drive(c, body);
                    changed = true;
                }
            }
            if (id.equals(OLD + "rocket_custom")) stack(c);
            if (id.equals(OLD + "entity_rideable_rocket") && c.contains("state", Tag.TAG_STRING)) {
                c.putInt("state", Math.max(0, STATES.indexOf(c.getString("state"))));
            }
            if (c.contains("capsule") && c.contains("stages") && c.getString("capsule").startsWith(OLD)) rocket(c);
            for (String key : new ArrayList<>(c.getAllKeys())) {
                Tag value = c.get(key);
                if (value instanceof StringTag str) {
                    String text = ImportIoCompat.asString(str);
                    if (text.startsWith(OLD) && !key.equals("name") && !key.equals("CustomName")) {
                        c.putString(key, remap(text));
                        changed = true;
                    }
                } else if (value instanceof CompoundTag || value instanceof ListTag) changed |= rewrite(value);
            }
        } else if (tag instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                Tag value = list.get(i);
                if (value instanceof StringTag str) {
                    String text = ImportIoCompat.asString(str);
                    if (text.startsWith(OLD)) {
                        list.set(i, StringTag.valueOf(remap(text)));
                        changed = true;
                    }
                } else changed |= rewrite(value);
            }
        }
        return changed;
    }
}

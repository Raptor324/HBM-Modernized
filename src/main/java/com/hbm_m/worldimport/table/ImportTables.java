package com.hbm_m.worldimport.table;

import com.hbm_m.worldimport.api.WorldImportExtension;
import com.hbm_m.worldimport.api.WorldImportExtensions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Central lazily-loaded bundle of clean-room mapping tables for external {@code hbm:*} imports. */
public final class ImportTables {

    private static final String BASE = "/assets/hbm_m/worldimport/";

    /** Multiplexed items that must NEVER be registered as bare MissingMappings/Registry aliases. */
    private static final Set<String> ALIAS_BLACKLIST = Set.of(
            "hbm:cell",
            "hbm:fluid_identifier",
            "hbm:fluid_identifier_multi",
            "hbm:battery_redstone",
            "hbm:capacitor_spark",
            "hbm:fluid_barrel_infinite",
            "hbm:fluid_tank",
            "hbm:machine_fluid_tank",
            "hbm:machine_fluidtank",
            "hbm:machine_battery",
            "hbm:machine_battery_redd",
            "hbm:barrel",
            "hbm:barrel_steel",
            "hbm:barrel_iron",
            "hbm:barrel_tcalloy",
            "hbm:barrel_plastic",
            "hbm:barrel_antimatter",
            "hbm:iron_crate",
            "hbm:steel_crate",
            "hbm:desh_crate",
            "hbm:tungsten_crate",
            "hbm:template_crate",
            "hbm:multiblock_cell"
    );

    private static volatile ImportTables INSTANCE;

    public final BlockMappingTable blocks;
    public final ItemMappingTable items;
    public final SimpleIdTable blockEntities;
    public final SimpleIdTable fluids;
    public final SimpleIdTable entities;
    public final SimpleIdTable biomes;
    public final SimpleIdTable effects;
    public final SimpleIdTable lootTables;
    public final SimpleIdTable advancements;

    private ImportTables() {
        this.blocks = BlockMappingTable.load(BASE + "blocks.tsv");
        this.items = ItemMappingTable.load(BASE + "items.tsv");
        this.blockEntities = SimpleIdTable.load(BASE + "block_entities.tsv");
        this.fluids = SimpleIdTable.load(BASE + "fluids.tsv");
        this.entities = SimpleIdTable.load(BASE + "entities.tsv");
        this.biomes = SimpleIdTable.load(BASE + "biomes.tsv");
        this.effects = SimpleIdTable.load(BASE + "effects.tsv");
        this.lootTables = SimpleIdTable.load(BASE + "loot_tables.tsv");
        this.advancements = SimpleIdTable.load(BASE + "advancements.tsv");
        for (WorldImportExtension ext : WorldImportExtensions.all()) {
            ext.registerTables(this);
        }
    }

    public static ImportTables get() {
        ImportTables local = INSTANCE;
        if (local == null) {
            synchronized (ImportTables.class) {
                local = INSTANCE;
                if (local == null) {
                    local = new ImportTables();
                    INSTANCE = local;
                }
            }
        }
        return local;
    }

    public static boolean isSourceId(String id) {
        return id != null && id.startsWith("hbm:");
    }

    /** Strictly unconditional 1:1 block aliases (safe for MissingMappings / Registry aliases). */
    public Map<String, String> safeBlockAliases() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<BlockMappingTable.Row>> e : blocks.rows().entrySet()) {
            String src = e.getKey();
            if (!isSourceId(src) || ALIAS_BLACKLIST.contains(src)) continue;
            List<BlockMappingTable.Row> list = e.getValue();
            if (list.size() != 1) continue;
            BlockMappingTable.Row row = list.get(0);
            if (row.action() == BlockMappingTable.Action.MAP
                    && row.match().isEmpty()
                    && row.targetId().startsWith("hbm_m:")) {
                out.put(src, row.targetId());
            }
        }
        return out;
    }

    /** Strictly unconditional 1:1 item aliases (excludes NBT-multiplexed items like {@code hbm:cell}). */
    public Map<String, String> safeItemAliases() {
        Map<String, String> out = new LinkedHashMap<>();
        for (ItemMappingTable.Row row : items.all().values()) {
            if (!isSourceId(row.sourceId()) || ALIAS_BLACKLIST.contains(row.sourceId())) continue;
            if (row.mode() == ItemMappingTable.Mode.MAP && row.targetId().startsWith("hbm_m:")) {
                out.put(row.sourceId(), row.targetId());
            }
        }
        return out;
    }

    /** Strictly unconditional 1:1 entity aliases. */
    public Map<String, String> safeEntityAliases() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : entities.all().entrySet()) {
            if (isSourceId(e.getKey()) && e.getValue().startsWith("hbm_m:")) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    public String mapFluid(String sourceFluid) {
        if (sourceFluid == null || sourceFluid.isEmpty() || sourceFluid.equals("minecraft:empty")
                || sourceFluid.equals("none") || sourceFluid.equals("hbm:none")) {
            return "minecraft:empty";
        }
        if (sourceFluid.equals("minecraft:water") || sourceFluid.equals("minecraft:lava")) {
            return sourceFluid;
        }
        String normalized = sourceFluid.contains(":") ? sourceFluid : "hbm:" + sourceFluid;
        if (normalized.endsWith("_flowing")) {
            normalized = normalized.substring(0, normalized.length() - "_flowing".length());
        }
        String mapped = fluids.get(normalized);
        if (mapped != null) return mapped;
        if (normalized.startsWith("hbm:")) {
            return "hbm_m:" + normalized.substring(4);
        }
        return sourceFluid;
    }
}

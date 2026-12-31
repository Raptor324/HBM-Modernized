package com.hbm_m.main;

import java.util.Map;

/** Shared table of legacy port IDs (Forge: MissingMappingsEvent, NeoForge: registry alias). */
public final class LegacyIds {

    /**
     * Renamed port IDs (old -> new) so existing worlds keep their blocks/items.
     * barrel_yellow: duplicate barrel variant, now under the original ID yellow_barrel.
     * barrel_vitrified: vitrified barrel, now under the original ID vitrified_barrel.
     * metal_door / deco_steel_scaffold: earlier port IDs for door_metal / steel_scaffold.
     * insulator: duplicate port ID of plate_polymer (original ModItems.plate_polymer "Insulator").
     */
    public static final Map<String, String> MAP = Map.ofEntries(
            Map.entry("barrel_yellow", "yellow_barrel"),
            Map.entry("barrel_vitrified", "vitrified_barrel"),
            Map.entry("metal_door", "door_metal"),
            Map.entry("deco_steel_scaffold", "steel_scaffold"),
            Map.entry("insulator", "plate_polymer"),
            // naval_mine: duplicate port ID of the original mine_naval.
            Map.entry("naval_mine", "mine_naval"),
            // key_pin: only the base class ItemKeyPin, never registered as its own item in the original.
            Map.entry("key_pin", "key"),
            // fensu: port placeholder "Industrial Fan (WIP)" with FENSU model, actual FENSU = machine_fensu.
            Map.entry("fensu", "machine_fensu"),
            // turbine: WIP duplicate of the large steam turbine (original machine_large_turbine), block + item removed.
            Map.entry("turbine", "machine_large_turbine"),
            // Duplicate port IDs -> original ID (original: ingot_aluminium, plate_aluminium, block_aluminium, ore_aluminium,
            // ingot_th232, powder_ash@WOOD, part_generic@LDE, missile_anti_ballistic).
            Map.entry("aluminum_ingot", "ingot_aluminium"),
            Map.entry("plate_aluminum", "plate_aluminium"),
            Map.entry("block_aluminum", "block_aluminium"),
            Map.entry("aluminum_ore", "ore_aluminium"),
            Map.entry("thorium_ingot", "th232_ingot"),
            Map.entry("wood_ash_powder", "ash_wood"),
            Map.entry("low_density_element", "part_generic_lde"),
            Map.entry("missile_abm", "missile_anti_ballistic"),
            // cinnabar: doppelte Port-ID, Original ModItems.cinnebar (Schreibweise "cinnebar")
            Map.entry("cinnabar", "cinnebar"),
            // centrifuge: earlier port ID, original is machine_centrifuge.
            Map.entry("centrifuge", "machine_centrifuge"),
            // Port blocks concrete_colored_<typ>/concrete_hazard = original concrete_colored_ext@<TYP>
            Map.entry("concrete_colored_bronze", "concrete_colored_ext_bronze"),
            Map.entry("concrete_colored_indigo", "concrete_colored_ext_indigo"),
            Map.entry("concrete_colored_machine", "concrete_colored_ext_machine"),
            Map.entry("concrete_colored_machine_stripe", "concrete_colored_ext_machine_stripe"),
            Map.entry("concrete_colored_pink", "concrete_colored_ext_pink"),
            Map.entry("concrete_colored_purple", "concrete_colored_ext_purple"),
            Map.entry("concrete_colored_sand", "concrete_colored_ext_sand"),
            Map.entry("concrete_hazard", "concrete_colored_ext_hazard"),
            // toxic_fluid_block: emergency merge name of the radioactive fluid, toxic_block in the original.
            Map.entry("toxic_fluid_block", "toxic_block"),
            // resource_bauxite: doppelte Port-ID von stone_resource_bauxite (Original stone_resource@BAUXITE).
            Map.entry("resource_bauxite", "stone_resource_bauxite"),
            // resource_*: duplicate port IDs of stone_resource_* (Original BlockResourceStone).
            Map.entry("resource_asbestos", "stone_resource_asbestos"),
            Map.entry("resource_hematite", "stone_resource_hematite"),
            Map.entry("resource_limestone", "stone_resource_limestone"),
            Map.entry("resource_malachite", "stone_resource_malachite"),
            Map.entry("resource_sulfur", "stone_resource_sulfur"),
            // limestone: duplicate port item dropped by resource_limestone (Original has only stone_resource@LIMESTONE + powder_limestone).
            Map.entry("limestone", "stone_resource_limestone"),
            // ingot_phosphorus: duplicate port ID of phosphorus_ingot (ModMaterials.PHOSPHORUS INGOT).
            Map.entry("ingot_phosphorus", "phosphorus_ingot"),
            // saltpeter, sequestrum, sequestrum_ore: duplicate port IDs of niter / niter_ore (Original ModItems.niter / ModBlocks.ore_niter).
            Map.entry("saltpeter", "niter"),
            Map.entry("sequestrum", "niter"),
            Map.entry("sequestrum_ore", "niter_ore"),
            // Duplicate ore blocks registered alongside canonical worldgen ore IDs.
            Map.entry("ore_australium", "australium_ore"),
            Map.entry("ore_nether_plutonium", "nether_plutonium_ore"),
            Map.entry("ore_nether_tungsten", "nether_tungsten_ore"),
            Map.entry("ore_rare", "rareground_ore"),
            // Duplicate terrain, explosive, and deco blocks -> canonical 1.7.10 IDs.
            Map.entry("depth_stone", "stone_depth"),
            Map.entry("depth_stone_nether", "stone_depth_nether"),
            Map.entry("gneiss_stone", "stone_gneiss"),
            Map.entry("dead_dirt", "dirt_dead"),
            Map.entry("waste_grass", "waste_earth"),
            Map.entry("emp", "emp_bomb"),
            Map.entry("explosive_charge", "det_charge"),
            Map.entry("nuclear_charge", "det_nuke"),
            Map.entry("deco_aluminium", "deco_aluminum"),
            // fireclay_ball: duplicate port ID of ball_fireclay (Original ModItems.ball_fireclay).
            Map.entry("fireclay_ball", "ball_fireclay"));

    private LegacyIds() {}
}

package com.hbm_m.worldimport.machine;

import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of pure NBT-to-NBT {@link MachineSpec} definitions for Stage 1 machines (top 60-80 BEs).
 * Unlisted block entities fall back to generic inventory + key-parking conversion.
 */
public final class MachineConverterRegistry {

    private static final Map<String, MachineSpec> SPECS = new LinkedHashMap<>();

    static {
        // Battery modes: source (0=in, 1=buf, 2=out, 3=off) -> hbm_m (0=both, 1=in, 2=out, 3=off)
        String[] batteryModes = {"1", "0", "2", "3"};
        String[] priorities = {"LOW", "NORMAL", "HIGH"};

        add("hbm:bedrock_ore", "hbm_m:ore_bedrock_mineral").field("tier", "tier").derived("resource");

        // Assembly & machining
        add("hbm:machine_assembly_machine", "hbm_m:advanced_assembly_machine_be")
                .power().tankCompound("i", "input_tank").tankCompound("o", "output_tank");
        add("hbm:machine_assembler", "hbm_m:machine_assembler_be")
                .power().slots(0, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, -1, -1, -1, 5, 1, 2, 3, 4);
        add("hbm:machine_arc_furnace", "hbm_m:arc_furnace_be").power();
        add("hbm:machine_arc_welder", "hbm_m:arc_welder_be")
                .power().tankFlat("t", "tank").field("progress", "progress").field("processTime", "processTime");
        add("hbm:machine_soldering_station", "hbm_m:soldering_station_be")
                .power().tankFlat("tank", "tank").field("progress", "progress")
                .field("processTime", "processTime").field("collisionPrevention", "collision");
        add("hbm:machine_press", "hbm_m:press_be")
                .field("burnTime", "burnTime").field("delay", "delay").field("speed", "speed")
                .field("progress", "press").field("isRetracting", "isRetracting");
        add("hbm:machine_shredder", "hbm_m:shredder").power().field("progress", "progress");
        add("hbm:machine_electric_furnace", "hbm_m:electric_furnace_be").power().field("progress", "progress");
        add("hbm:machine_centrifuge", "hbm_m:machine_centrifuge_be").power().slots(1, 0, 2, 3, 4, 5);
        add("hbm:machine_gascent", "hbm_m:machine_gascent_be")
                .power().tankFlat("tank", "tank").field("progress", "progress").pseudoTanks();
        add("hbm:machine_mixer", "hbm_m:mixer_be")
                .power().tankCompound("tank0", "tank_0").tankCompound("tank1", "tank_1").tankCompound("tank2", "tank_2")
                .field("progress", "progress");
        add("hbm:machine_crystallizer", "hbm_m:crystallizer")
                .power().tankCompound("tankNew", "tank").field("progress", "progress");
        add("hbm:machine_cyclotron", "hbm_m:cyclotron_be")
                .power().tankFlat("t0", "t0").tankFlat("t1", "t1").tankFlat("t2", "t2").field("progress", "progress");
        add("hbm:machine_ore_slopper", "hbm_m:ore_slopper_be")
                .power().slots(2, 3, 4, 5, 6, 7, 8, 0).tankFlat("water", "tank").field("progress", "progress");
        add("hbm:machine_excavator", "hbm_m:mining_drill_be")
                .power("p").slots(4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 0).tankFlat("tank", "tank")
                .field("d", "enable_drill").field("c", "enable_crusher").field("w", "enable_walling")
                .field("v", "enable_veinminer").field("s", "enable_silktouch").field("t", "target_depth");
        add("hbm:machine_drill", "hbm_m:derrick_be")
                .power().slots(0).tankFlat("t0", "t0").tankFlat("t1", "t1");
        add("hbm:machine_pumpjack", "hbm_m:pumpjack_be").power();
        add("hbm:machine_refinery", "hbm_m:refinery_be")
                .power().tankCompound("input", "tank_0").tankCompound("heavy", "tank_1").tankCompound("naphtha", "tank_2")
                .tankCompound("light", "tank_3").tankCompound("petroleum", "tank_4").field("sulfur", "sulfurProgress");
        add("hbm:machine_chemical_plant", "hbm_m:chemical_plant_be")
                .power().tankCompound("i0", "inputTank0").tankCompound("i1", "inputTank1").tankCompound("i2", "inputTank2")
                .tankCompound("o0", "outputTank0").tankCompound("o1", "outputTank1").tankCompound("o2", "outputTank2");
        add("hbm:machine_chemical_factory", "hbm_m:chemical_factory_be").power();
        add("hbm:machine_fracking_tower", "hbm_m:hydraulic_frackining_tower_be")
                .power().tankCompound("t0", "oilTank").tankCompound("t1", "gasTank").tankCompound("t2", "fracksolTank");
        add("hbm:machine_catalytic_reformer", "hbm_m:catalytic_reformer_be").power();
        add("hbm:machine_hydrotreater", "hbm_m:hydrotreater_be").power();
        add("hbm:machine_liquefactor", "hbm_m:liquefactor_be").power();
        add("hbm:machine_vacuum_distill", "hbm_m:vacuum_distill_be").power();
        add("hbm:machine_deuterium_tower", "hbm_m:deuterium_tower_be").power();
        add("hbm:machine_flare", "hbm_m:flare_stack_be").power();
        add("hbm:machine_silex", "hbm_m:silex_be").power();
        add("hbm:machine_fel", "hbm_m:fel_be").power();
        add("hbm:machine_turbofan", "hbm_m:turbofan_be").power();

        // Furnaces & foundry (crucible in hbm_m 0.3.0 already uses 72 quanta/ingot matching 1.7.10)
        add("hbm:machine_blast_furnace", "hbm_m:machine_blast_furnace_be")
                .field("fuel", "bf_fuel").field("progress", "bf_progress")
                .tankCompound("t0", "tank_air").tankCompound("t1", "tank_flue");
        add("hbm:heater_oven", "hbm_m:heating_oven_be").field("burnTime", "burnTime");
        add("hbm:machine_furnace_combination", "hbm_m:combination_oven_be")
                .tankFlat("tank", "tank").field("progress", "progress");
        add("hbm:machine_crucible", "hbm_m:crucible_be")
                .field("heat", "heat").field("progress", "progress")
                .field("recipe", "recipe").field("recipeStack", "recipeStack").field("wasteStack", "wasteStack");
        add("hbm:foundry_basin", "hbm_m:foundry_basin_be")
                .field("type", "mat_type").field("amount", "mat_amount");
        add("hbm:foundry_channel", "hbm_m:foundry_channel_be")
                .field("type", "mat_type").field("amount", "mat_amount");
        add("hbm:foundry_outlet", "hbm_m:foundry_outlet_be")
                .field("invert", "invertRedstone").field("invertFilter", "invertFilter").field("filter", "filter");

        // Energy, boilers, turbines & storage
        add("hbm:machine_battery", "hbm_m:machine_battery_be")
                .power()
                .ordinalInt("redLow", "modeOnNoSignal", batteryModes)
                .ordinalInt("redHigh", "modeOnSignal", batteryModes)
                .ordinalString("priority", "priority", priorities);
        add("hbm:machine_battery_socket", "hbm_m:battery_socket_be")
                .power()
                .ordinalInt("redLow", "modeOnNoSignal", batteryModes)
                .ordinalInt("redHigh", "modeOnSignal", batteryModes)
                .ordinalString("priority", "priority", priorities);
        add("hbm:machine_battery_redd", "hbm_m:battery_redd_be").power();
        add("hbm:substation", "hbm_m:substation_be");
        add("hbm:large_pylon", "hbm_m:large_pylon");
        add("hbm:machine_wood_burner", "hbm_m:wood_burner_be")
                .power().slots(0, 1, -1, -1, -1, 2)
                .field("burnTime", "burnTime").field("maxBurnTime", "maxBurnTime").field("isOn", "enabled");
        add("hbm:machine_boiler", "hbm_m:industrial_boiler_be")
                .tankNested("water", "WaterTank", "water").tankNested("steam", "SteamTank", "steam")
                .field("heat", "Heat");
        add("hbm:machine_solar_boiler", "hbm_m:solar_boiler_be")
                .tankFlat("tank0", "tank_0").tankFlat("tank1", "tank_1");
        add("hbm:machine_large_turbine", "hbm_m:large_turbine_be")
                .power().tankFlat("water", "water").tankFlat("steam", "steam");
        add("hbm:machine_industrial_turbine", "hbm_m:industrial_turbine_be")
                .power().tankFlat("input", "steam").tankFlat("output", "spent").field("spin", "spin");
        add("hbm:machine_chungus", "hbm_m:machine_chungus_be")
                .power().tankFlat("steam", "steam").tankFlat("water", "spent");
        add("hbm:machine_turbine", "hbm_m:turbine_be")
                .power().tankFlat("steam", "input").tankFlat("water", "output");
        add("hbm:machine_tower_large", "hbm_m:cooling_tower_be")
                .tankFlat("input", "tank_0").tankFlat("output", "tank_1");
        add("hbm:machine_tower_small", "hbm_m:tower_small_be")
                .tankFlat("input", "tank_0").tankFlat("output", "tank_1");
        add("hbm:machine_condenser", "hbm_m:steam_condenser_be")
                .tankFlat("input", "input_steam").tankFlat("output", "output_water");

        // Fluids, pipes, barrels, tanks
        add("hbm:fluid_duct", "hbm_m:fluid_duct_be").field("type", "FluidType");
        add("hbm:fluid_valve", "hbm_m:fluid_valve_be").field("type", "FluidType");
        add("hbm:fluid_pump", "hbm_m:fluid_pump_be").tankFlat("t", "t").field("buffer", "bufferSize");
        add("hbm:machine_fluid_tank", "hbm_m:fluid_tank_be")
                .inventoryKey("Inventory").tankCompound("tank", "tank").field("mode", "mode")
                .field("exploded", "exploded").field("onFire", "onFire");
        add("hbm:machine_fluidtank", "hbm_m:fluid_tank_be")
                .inventoryKey("Inventory").tankCompound("tank", "tank").field("mode", "mode")
                .field("exploded", "exploded").field("onFire", "onFire");
        for (String barrel : new String[]{"barrel", "barrel_iron", "barrel_steel", "barrel_tcalloy", "barrel_plastic", "barrel_antimatter"}) {
            String target = barrel.equals("barrel") ? "hbm_m:barrel_steel_be" : "hbm_m:" + barrel + "_be";
            add("hbm:" + barrel, target).tankCompound("tank", "tank").field("mode", "mode");
        }
        add("hbm:machine_bat9000", "hbm_m:bat9000_be").tankCompound("tank", "tank").field("mode", "mode");

        // Reactors & RBMK columns
        add("hbm:machine_zirnox", "hbm_m:zirnox_be")
                .tankNested("water", "WaterTank", "water")
                .tankNested("steam", "SteamTank", "steam")
                .tankNested("carbondioxide", "Co2Tank", "co2")
                .field("heat", "heat").field("pressure", "pressure")
                .field("isOn", "isOn").field("redstonePowered", "redstonePowered");
        add("hbm:machine_reactor", "hbm_m:breeder").slots(0, 2);
        add("hbm:machine_watz", "hbm_m:watz_powerplant_be").power();
        add("hbm:core_emitter", "hbm_m:core_emitter_be").power();
        add("hbm:core_injector", "hbm_m:core_injector_be");
        add("hbm:core_receiver", "hbm_m:core_receiver_be").power();

        add("hbm:rbmk_fuel_rod", "hbm_m:rbmk_rod_be")
                .field("hasRod", "hasRod").field("fluxQuantity", "fluxQuantity").field("fluxMod", "fluxMod");
        add("hbm:rbmk_control_rod", "hbm_m:rbmk_control_be")
                .field("level", "level").field("targetLevel", "targetLevel")
                .ordinalString("color", "color", "RED", "YELLOW", "GREEN", "BLUE", "PURPLE");
        add("hbm:rbmk_control_rod_auto", "hbm_m:rbmk_control_auto_be")
                .field("level", "level").field("targetLevel", "targetLevel")
                .field("levelLower", "levelLower").field("levelUpper", "levelUpper")
                .field("heatLower", "heatLower").field("heatUpper", "heatUpper")
                .ordinalString("function", "function", "LINEAR", "QUAD_UP", "QUAD_DOWN");
        add("hbm:rbmk_boiler", "hbm_m:rbmk_boiler_be").tankFlat("feed", "water").tankFlat("steam", "steam");
        add("hbm:rbmk_cooler", "hbm_m:rbmk_cooler_be").tankFlat("cold", "t0").tankFlat("hot", "t1");
        add("hbm:rbmk_heater", "hbm_m:rbmk_heater_be").tankFlat("feed", "input").tankFlat("steam", "output");
        add("hbm:rbmk_outgasser", "hbm_m:rbmk_outgasser_be");
        add("hbm:rbmk_storage", "hbm_m:rbmk_storage_be");
        add("hbm:rbmk_autoloader", "hbm_m:rbmk_autoloader_be");
        add("hbm:rbmk_steam_inlet", "hbm_m:rbmk_steam_inlet_be").tankFlat("tank", "tank");
        add("hbm:rbmk_steam_outlet", "hbm_m:rbmk_steam_outlet_be").tankFlat("tank", "tank");
        add("hbm:rbmk_panel", "hbm_m:rbmk_panel_be").field("tX", "lx").field("tY", "ly").field("tZ", "lz");
        for (String col : new String[]{"rbmk_absorber", "rbmk_blank", "rbmk_moderator", "rbmk_reflector", "rbmk_console", "rbmk_crane_console"}) {
            add("hbm:" + col, "hbm_m:" + col + "_be");
        }
        for (MachineSpec spec : SPECS.values()) {
            if (spec.sourceBeId.startsWith("hbm:rbmk_") && !spec.sourceBeId.contains("steam_")) {
                spec.field("heat", "heat").field("reasimWater", "reasimWater").field("reasimSteam", "reasimSteam");
            }
        }

        // Turrets, missiles, radar, crates, doors, misc
        for (String turret : new String[]{"arty", "chekhov", "friendly", "fritz", "himars", "howard", "jeremy", "maxwell", "richard", "sentry", "tauon"}) {
            // source: 0 chip, 1-9 ammo, 10 battery -> hbm_m: 0-8 ammo, 9 battery
            add("hbm:turret_" + turret, "hbm_m:turret_" + turret + "_be")
                    .power().slots(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)
                    .field("isOn", "is_on")
                    .field("targetPlayers", "target_players")
                    .field("targetAnimals", "target_animals")
                    .field("targetMobs", "target_mobs")
                    .field("targetMachines", "target_machines");
        }
        add("hbm:machine_launch_pad", "hbm_m:launch_pad_be")
                .power().tankFlat("t0", "T0").tankFlat("t1", "T1").field("delay", "launchpad_delay");
        add("hbm:machine_launch_pad_rusted", "hbm_m:launch_pad_rusted_be")
                .power().slots(0, 1, 2, 3).tankFlat("t0", "T0").tankFlat("t1", "T1");
        add("hbm:machine_soyuz_launcher", "hbm_m:soyuz_launcher_be")
                .power().tankFlat("fuel", "fuel").tankFlat("oxidizer", "oxidizer").field("mode", "soyuz_mode");
        add("hbm:machine_missile_assembly", "hbm_m:missile_assembly_be");
        add("hbm:machine_radar", "hbm_m:radar_be")
                .power().field("scanMissiles", "scan_missiles").field("scanPlayers", "scan_players")
                .field("scanShells", "scan_shells").field("smartMode", "smart_mode")
                .field("redMode", "red_mode").field("showMap", "show_map");
        add("hbm:machine_satlinker", "hbm_m:machine_satlinker_be");
        add("hbm:nuke_fat_man", "hbm_m:nuke_fat_man_be").field("customName", "CustomName");
        add("hbm:nuke_prototype", "hbm_m:nuke_prototype_be").field("customName", "CustomName");
        add("hbm:landmine", "hbm_m:landmine_be").field("primed", "primed").field("waiting", "waiting");
        for (String crate : new String[]{"iron", "steel", "desh", "tungsten", "template"}) {
            add("hbm:" + crate + "_crate", "hbm_m:" + crate + "_crate_be");
        }
        for (String id : new String[]{"hbm:door", "hbm:door_generic"}) {
            add(id, "hbm_m:door")
                    .field("state", "state").field("openTicks", "openTicks").field("animStartTime", "animStartTime")
                    .field("lock", "lock").field("isLocked", "isLocked").field("lockMod", "lockMod")
                    .field("cheesable", "cheesable").field("redstoned", "redstoneState");
        }
        add("hbm:cargo_elevator", "hbm_m:cargo_elevator_be")
                .field("extension", "extension").field("height", "height");
        add("hbm:ore_bedrock_mineral", "hbm_m:ore_bedrock_mineral")
                .field("tier", "tier").field("fluid", "acid_type").field("amount", "acid_amount");
    }

    private MachineConverterRegistry() {}

    private static MachineSpec add(String sourceId, String targetId) {
        MachineSpec spec = new MachineSpec(sourceId, targetId);
        SPECS.put(sourceId, spec);
        return spec;
    }

    public static MachineSpec getOrGeneric(String sourceBeId, String fallbackTargetBeId) {
        if ("hbm:door_generic".equals(sourceBeId) && !"hbm_m:door".equals(fallbackTargetBeId)) {
            return new MachineSpec(sourceBeId, fallbackTargetBeId);
        }
        MachineSpec spec = SPECS.get(sourceBeId);
        if (spec != null) return spec;
        return new MachineSpec(sourceBeId, fallbackTargetBeId);
    }

    public static CompoundTag convert(CompoundTag srcBe, String targetBeId, ImportTables tables, String where, ListTag leftovers) {
        return getOrGeneric(srcBe.getString("id"), targetBeId).convert(srcBe, tables, where, leftovers);
    }

    public static int specCount() {
        return SPECS.size();
    }
}

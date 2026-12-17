package com.hbm_m.datagen.assets;
//? if forge {
import java.util.LinkedHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.generic.BlockAbsorber;
import com.hbm_m.client.render.missile.MissileFormFactorModels;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.main.MainRegistry;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import org.joml.Matrix4f;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.armortrim.TrimMaterial;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.model.generators.CustomLoaderBuilder;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.common.data.ExistingFileHelper;
import com.hbm_m.client.render.missile.MissileItemModelDefinitions;

public class ModItemModelProvider extends ItemModelProvider {

    private static LinkedHashMap<ResourceKey<TrimMaterial>, Float> trimMaterials = new LinkedHashMap<>();    static {
        trimMaterials.put(TrimMaterials.QUARTZ, 0.1F);
        trimMaterials.put(TrimMaterials.IRON, 0.2F);
        trimMaterials.put(TrimMaterials.NETHERITE, 0.3F);
        trimMaterials.put(TrimMaterials.REDSTONE, 0.4F);
        trimMaterials.put(TrimMaterials.COPPER, 0.5F);
        trimMaterials.put(TrimMaterials.GOLD, 0.6F);
        trimMaterials.put(TrimMaterials.EMERALD, 0.7F);
        trimMaterials.put(TrimMaterials.DIAMOND, 0.8F);
        trimMaterials.put(TrimMaterials.LAPIS, 0.9F);
        trimMaterials.put(TrimMaterials.AMETHYST, 1.0F);
    }

    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, RefStrings.MODID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        generateMissileItemModels();

        // ICF-Pellet: zwei Lagen wie im Original (requiresMultipleRenderPasses) - unten der
        // eingefaerbte Huellring icf_pellet_bg, darueber die unveraenderte Pelletgrafik.
        withExistingParent("icf_pellet", "item/generated")
                .texture("layer0", modLoc("item/icf_pellet_bg"))
                .texture("layer1", modLoc("item/icf_pellet"));

        // Мета-предметы вкладки Parts (PartTabMetaItems): плоская модель на свою текстуру
        // (или заданную layer0) либо двухслойная база+оверлей (dye/crayon).
        for (com.hbm_m.item.PartTabMetaItems.Entry e : com.hbm_m.item.PartTabMetaItems.entries()) {
            RegistrySupplier<Item> sup = com.hbm_m.item.PartTabMetaItems.get(e.id);
            if (sup == null || !sup.isPresent()) continue;
            if (e.layer1 != null) {
                withExistingParent(e.id, "item/generated")
                        .texture("layer0", modLoc("item/" + (e.layer0 != null ? e.layer0 : e.id)))
                        .texture("layer1", modLoc("item/" + e.layer1));
            } else {
                simpleItemModelByName(e.id, e.layer0 != null ? e.layer0 : e.id);
            }
        }

        // ЦИКЛ ДЛЯ СЛИТКОВ (единый реестр материалов)
        for (ModMaterials mat : ModMaterials.values()) {
            if (!mat.has(MaterialShape.INGOT)) continue;
            RegistrySupplier<Item> ingotObject = ModMaterialItems.get(mat, MaterialShape.INGOT);
            if (ingotObject != null && ingotObject.isPresent()) {
                ingotItem(ingotObject);
            }
        }

        // Wire Dense — specific materials (текстуры wire_dense/<имя>.png)
        for (String name : new String[]{"iron","aluminium","titanium","lead","copper","steel","gold","advanced_alloy","schrabidium","saturnite","combine_steel",
                "schrabidate","tungsten","neodymium","niobium","star_metal","bscco","magnetized_tungsten","dnt","red_copper","demomat"}) {
            withExistingParent("wire_dense_" + name, "item/generated")
                    .texture("layer0", modLoc("item/wire_dense/wire_dense_" + name));
        }

        // ЦИКЛ ДЛЯ ПОРОШКОВ (базовые и из слитков — единый реестр материалов)
        for (ModMaterials mat : ModMaterials.values()) {
            if (mat.has(MaterialShape.POWDER)) {
                RegistrySupplier<Item> powderObject = ModMaterialItems.get(mat, MaterialShape.POWDER);
                if (powderObject != null && powderObject.isPresent() && powderTextureExists(mat.getId())) {
                    powdersItem(powderObject);
                }
            }
            if (mat.has(MaterialShape.POWDER_TINY)) {
                RegistrySupplier<Item> tinyObject = ModMaterialItems.get(mat, MaterialShape.POWDER_TINY);
                if (tinyObject != null && tinyObject.isPresent() && powderTinyTextureExists(mat.getId())) {
                    tinyPowderItem(tinyObject);
                }
            }
        }

        // БАЗОВЫЕ ПОРОШКИ (всегда существуют)
        if (ModItems.DUST != null && ModItems.DUST.isPresent()) powderTexture(ModItems.DUST, "powders/dust");
        if (ModItems.DUST_TINY != null && ModItems.DUST_TINY.isPresent()) powderTexture(ModItems.DUST_TINY, "powders/tiny/dust_tiny");
        generatedItemIfTextureExists(ModItems.FALLOUT, "fallout");
        powderTexture(ModItems.POWDER_DESH_MIX, "powders/powder_desh_mix");
        powderTexture(ModItems.POWDER_NITAN_MIX, "powders/powder_nitan_mix");

        // Neu portierte, freistehende Pulver (Texturen bereits im Asset-Ordner vorhanden)
        powdersItem(ModItems.POWDER_SAWDUST);
        powdersItem(ModItems.POWDER_YELLOWCAKE);
        powdersItem(ModItems.POWDER_BALEFIRE);
        powdersItem(ModItems.POWDER_THERMITE);
        // Энерго-порошок (ориг. powder_power, текстура powder_energy_alt).
        powderTexture(ModItems.POWDER_POWER, "powder_power");
        // Фуллерен (ориг. 4376/5) — текстура ash-семейства powder_ash.fullerene.
        simpleItemModelByName("fullerene", "powders/powder_ash.fullerene");
        powdersItem(ModItems.POWDER_FERTILIZER);
        powdersItem(ModItems.POWDER_FLUX);
        powdersItem(ModItems.POWDER_MAGIC);
        powdersItem(ModItems.POWDER_ICE);
        powdersItem(ModItems.POWDER_SPARK_MIX);
        powdersItem(ModItems.POWDER_SEMTEX_MIX);
        powdersItem(ModItems.POWDER_DESH_READY);
        // Crushed Coltan (ориг. 4310 powder_coltan_ore) — своя текстура powder_coltan_ore.
        powderTexture(ModItems.POWDER_COLTAN, "powders/powder_coltan_ore");

        // Sentry-Turret Munition (MVP-Platzhalter, nutzt vorhandene Ammo-DGK-Textur)
        powderTexture(ModItems.TURRET_AMMO, "turret_ammo");

        // 1:1 ItemRenderLibrary (ammo_himars): 3D BEWLR via AmmoHIMARSItemRenderer (builtin/entity).
        builtinEntityItem("rocket_himars_standard");
        builtinEntityItem("rocket_himars_he");
        builtinEntityItem("rocket_himars_lava");
        builtinEntityItem("rocket_himars_mini_nuke");
        builtinEntityItem("rocket_himars_wp");
        builtinEntityItem("rocket_himars_thermobaric");
        builtinEntityItem("rocket_himars_single");
        builtinEntityItem("rocket_himars_single_tb");
        powderTexture(ModItems.ROCKET_TURRET_STANDARD, "rocket_turret_he");
        powderTexture(ModItems.ROCKET_TURRET_HEAT, "rocket_turret_heat");
        powderTexture(ModItems.ROCKET_TURRET_DEMO, "rocket_turret_demo");
        powderTexture(ModItems.ROCKET_TURRET_INC, "rocket_turret_inc");
        powderTexture(ModItems.ROCKET_TURRET_PHOSPHORUS, "rocket_turret_phosphorus");

        // Missile-Assembly-Teile (Platzhalter-Texturen, bis eigene Assets vorhanden sind)
        powderTexture(ModItems.MISSILE_FUSELAGE, "pipes_steel");
        powderTexture(ModItems.MISSILE_CHIP, "silicon_circuit");

        // Fix: diese Items hatten trotz vorhandener Texturen nie ein Item-Model (FileNotFoundException
        // beim Client-Start) - dadurch unsichtbar/Missing-Model-Icon im Creative-Tab.
        simpleItem(ModItems.WARHEAD_GENERIC_SMALL);
        simpleItem(ModItems.WARHEAD_GENERIC_MEDIUM);
        simpleItem(ModItems.WARHEAD_GENERIC_LARGE);
        simpleItem(ModItems.WARHEAD_BUSTER_SMALL);
        simpleItem(ModItems.WARHEAD_BUSTER_MEDIUM);
        simpleItem(ModItems.WARHEAD_BUSTER_LARGE);
        simpleItem(ModItems.WARHEAD_CLUSTER_SMALL);
        simpleItem(ModItems.WARHEAD_CLUSTER_MEDIUM);
        simpleItem(ModItems.WARHEAD_CLUSTER_LARGE);
        simpleItem(ModItems.WARHEAD_INCENDIARY_SMALL);
        simpleItem(ModItems.WARHEAD_INCENDIARY_MEDIUM);
        simpleItem(ModItems.WARHEAD_INCENDIARY_LARGE);
        simpleItem(ModItems.WARHEAD_MIRV);
        simpleItem(ModItems.WARHEAD_VOLCANO);

        // Alle Kassetten (Original {@code cassette}: eine Textur, Tracks per Titeldaten) teilen sich Grundbild
        // und Overlay; das Overlay faerbt ClientSetup.registerColors in der Trackfarbe ein.
        for (var sup : ModItems.CASSETTES) {
            withExistingParent(sup.getId().getPath(), "item/generated")
                    .texture("layer0", modLoc("item/cassette")).texture("layer1", modLoc("item/cassette_overlay"));
        }
        simpleItem(ModItems.WARHEAD_NUCLEAR);
        simpleItem(ModItems.THRUSTER_SMALL);
        simpleItem(ModItems.THRUSTER_MEDIUM);
        simpleItem(ModItems.THRUSTER_LARGE);
        simpleItem(ModItems.THRUSTER_NUCLEAR);
        simpleItem(ModItems.FUEL_TANK_SMALL);
        simpleItem(ModItems.FUEL_TANK_MEDIUM);
        simpleItem(ModItems.FUEL_TANK_LARGE);
        simpleItem(ModItems.MISSILE_ASSEMBLY);
        simpleItem(ModItems.MISSILE_SOYUZ_LANDER);
        simpleItem(ModItems.MISSILE_LAMBDA);
        simpleItem(ModItems.NEUTRON_REFLECTOR);
        simpleItem(ModItems.LOW_DENSITY_ELEMENT);
        simpleItem(ModItems.SAT_BASE);
        simpleItem(ModItems.SAT_LASER);
        simpleItem(ModItems.SAT_HEAD_LASER);
        simpleItem(ModItems.SAT_RADAR);
        simpleItem(ModItems.SAT_HEAD_RADAR);
        simpleItem(ModItems.SAT_MAPPER);
        simpleItem(ModItems.SAT_HEAD_MAPPER);
        simpleItem(ModItems.SAT_RESONATOR);
        simpleItem(ModItems.SAT_HEAD_RESONATOR);
        withExistingParent(ModItems.INGOT_TUNGSTEN_CARBIDE.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/ingot/ingot_tungsten_carbide"));
        // High-Speed Steel (= dura steel оригинала): текстура ingot_dura_steel.png / bolt.png оригинала.
        simpleItem(ModItems.INGOT_DURA_STEEL);
        simpleItem(ModItems.BOLT_DURA_STEEL);
        // Фосфор (ориг. ingot_phosphorus): текстура item/ingot_phosphorus.png портирована
        simpleItem(ModItems.INGOT_PHOSPHORUS);

        // The original is a single damage-variant item with one texture; the port splits it into
        // four items, so they all share that texture rather than inventing three new ones.
        for (var caller : java.util.List.of(ModItems.BOMB_CALLER_NAPALM,
                ModItems.BOMB_CALLER_CHLORINE, ModItems.BOMB_CALLER_ATOMIC, ModItems.BOMB_CALLER_ORANGE,
                ModItems.BOMB_CALLER_STINGER, ModItems.BOMB_CALLER_BOXCAR, ModItems.BOMB_CALLER_PC)) {
            withExistingParent(caller.getId().getPath(), "item/generated")
                    .texture("layer0", modLoc("item/bomb_caller"));
        }





        registerRadAbsorberItemModels();

        withExistingParent("large_vehicle_door", 
            modLoc("block/doors/large_vehicle_door_modern"));

        withExistingParent("round_airlock_door", 
            modLoc("block/doors/round_airlock_door_modern"));

        withExistingParent("transition_seal", 
            modLoc("block/doors/transition_seal"));

        withExistingParent("silo_hatch", 
            modLoc("block/doors/silo_hatch"));

        withExistingParent("silo_hatch_large", 
            modLoc("block/doors/silo_hatch_large"));

        withExistingParent("qe_containment_door", 
            modLoc("block/doors/qe_containment_door_modern"));

        withExistingParent("water_door", 
            modLoc("block/doors/water_door_modern"));

        withExistingParent("fire_door", 
            modLoc("block/doors/fire_door_modern"));

        withExistingParent("sliding_blast_door", 
            modLoc("block/doors/sliding_blast_door_modern"));

        withExistingParent("sliding_seal_door", 
            modLoc("block/doors/sliding_seal_door_modern"));

        withExistingParent("secure_access_door", 
            modLoc("block/doors/secure_access_door_modern"));

        withExistingParent("qe_sliding_door", 
            modLoc("block/doors/qe_sliding_door_modern"));

        withExistingParent("vault_door",
            modLoc("block/doors/vault_door_skin_101"));

        withExistingParent("cargo_door",
            modLoc("block/doors/cargo_door"));

        withExistingParent("blast_door",
            modLoc("block/doors/blast_door"));

        // Door items (flat icons like vanilla doors)
        withExistingParent(ModBlocks.METAL_DOOR.getId().getPath(), "item/generated")
            .texture("layer0", modLoc("item/" + ModBlocks.METAL_DOOR.getId().getPath()));
        withExistingParent(ModBlocks.DOOR_BUNKER.getId().getPath(), "item/generated")
            .texture("layer0", modLoc("item/" + ModBlocks.DOOR_BUNKER.getId().getPath()));
        withExistingParent(ModBlocks.DOOR_OFFICE.getId().getPath(), "item/generated")
            .texture("layer0", modLoc("item/" + ModBlocks.DOOR_OFFICE.getId().getPath()));

        // РЕГИСТРАЦИЯ МОДЕЛЕЙ ДЛЯ УНИКАЛЬНЫХ ПРЕДМЕТОВ 
        // Для предметов, зарегистрированных вручную, мы также можем генерировать модели.
        simpleItem(ModMaterialItems.get(ModMaterials.PLUTONIUM, MaterialShape.BILLET));
        simpleItem(ModItems.BALL_TNT);
        simpleItem(ModItems.DEFUSER);
        simpleItem(ModItems.AIRSTRIKE_AGENT);
        simpleItem(ModItems.OIL_DETECTOR);
        simpleItem(ModItems.MULTI_DETONATOR);
        simpleItem(ModItems.AIRSTRIKE_TEST);
        simpleItem(ModItems.AIRSTRIKE_HEAVY);
        simpleItem(ModItems.DETONATOR);
        simpleItem(ModItems.FAT_MAN_EXPLOSIVE);
        simpleItem(ModItems.FAT_MAN_IGNITER);
        simpleItem(ModItems.FAT_MAN_CORE);
        simpleItem(ModItems.CELL_SAS3);
        simpleItem(ModItems.ROD_QUAD_LEAD);
        simpleItem(ModItems.ROD_QUAD_NP237);
        simpleItem(ModItems.ROD_QUAD_URANIUM);
        simpleItem(ModItems.DESIGNATOR);
        simpleItem(ModItems.RANGEFINDER);
        simpleItem(ModItems.DESIGNATOR_RANGE);
        simpleItem(ModItems.DESIGNATOR_MANUAL);
        simpleItem(ModMaterialItems.get(ModMaterials.SCRAP, MaterialShape.SCRAP));
        simpleItem(ModMaterialItems.get(ModMaterials.COMBINE_SCRAP, MaterialShape.SCRAP));
        simpleItem(ModMaterialItems.get(ModMaterials.SCRAP_NUCLEAR, MaterialShape.SCRAP));
        simpleItem(ModMaterialItems.get(ModMaterials.SCRAP_OIL, MaterialShape.SCRAP));
        // Литейные отходы (порт ItemScraps): запечённые текстуры item/scraps_<id>.png
        for (com.hbm_m.item.material.ModMaterialItems.ScrapEntry scrap : ModMaterialItems.scrapEntries()) {
            if (ModMaterialItems.scrapItem(scrap.mat()) == null) continue;
            withExistingParent("scraps_" + scrap.mat().getId(), "item/generated")
                    .texture("layer0", modLoc("item/scraps_" + scrap.mat().getId()));
        }
        simpleItem(ModItems.BLACK_HOLE);
        simpleItem(ModItems.PELLET_ANTIMATTER);
        simpleItem(ModItems.FLAME_PONY);
        simpleItem(ModItems.CRT_DISPLAY);
        simpleItem(ModItems.MAGNETRON);
        simpleItem(ModItems.TURBINE_TITANIUM);
        simpleItem(ModItems.SEQUESTRUM);
        simpleItem(ModItems.BLADE_STEEL);
        simpleItem(ModItems.BLADE_TITANIUM);
        simpleItem(ModItems.BLADE_ALLOY);
        simpleItem(ModItems.BLADE_TEST);
        simpleItem(ModItems.GEIGER_COUNTER);
        simpleItem(ModItems.DOSIMETER);
        simpleItem(ModItems.DIGAMMA_DIAGNOSTIC);
        
        // Music disc
        withExistingParent(ModItems.MUSIC_DISC_BUNKER.getId().getPath(), "item/generated")
                .texture("layer0", mcLoc("item/music_disc_13"));
        withExistingParent(ModItems.MUSIC_DISC_GLASS.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/record_glass"));
        withExistingParent(ModItems.MUSIC_DISC_CH.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/record_ch"));

        simpleItem(ModItems.HEART_PIECE);
        simpleItem(ModItems.HEART_CONTAINER);
        simpleItem(ModItems.HEART_BOOSTER);
        simpleItem(ModItems.HEART_FAB);
        simpleItem(ModItems.BLACK_DIAMOND);
        simpleItem(ModItems.GHIORSIUM_CLADDING);
        simpleItem(ModItems.DESH_CLADDING);
        simpleItem(ModItems.LEAD_CLADDING);
        simpleItem(ModItems.RUBBER_CLADDING);
        simpleItem(ModItems.PAINT_CLADDING);
        simpleItem(ModItems.CLADDING_IRON);
        simpleItem(ModItems.CLADDING_OBSIDIAN);
        simpleItem(ModItems.RADAWAY);
        simpleItem(ModItems.RADAWAY_STRONG);
        simpleItem(ModItems.SINGULARITY_COUNTER_RESONANT);
        simpleItem(ModItems.SINGULARITY_SUPER_HEATED);
        simpleItem(ModItems.SINGULARITY_SPARK);
        simpleItem(ModItems.EUPHEMIUM_KIT);
        simpleItem(ModItems.RADAWAY_FLUSH);
        simpleItem(ModItems.CREATIVE_BATTERY);
        simpleItem(ModItems.TEMPLATE_FOLDER);

        // Machine upgrades
        simpleItem(ModItems.UPGRADE_SPEED_1);
        simpleItem(ModItems.UPGRADE_SPEED_2);
        simpleItem(ModItems.UPGRADE_SPEED_3);
        simpleItem(ModItems.UPGRADE_STACK_1);
        simpleItem(ModItems.UPGRADE_STACK_2);
        simpleItem(ModItems.UPGRADE_STACK_3);
        simpleItem(ModItems.UPGRADE_EJECTOR_1);
        simpleItem(ModItems.UPGRADE_EJECTOR_2);
        simpleItem(ModItems.UPGRADE_EJECTOR_3);
        simpleItem(ModItems.UPGRADE_EFFECT_1);
        simpleItem(ModItems.UPGRADE_EFFECT_2);
        simpleItem(ModItems.UPGRADE_EFFECT_3);
        simpleItem(ModItems.UPGRADE_POWER_1);
        simpleItem(ModItems.UPGRADE_POWER_2);
        simpleItem(ModItems.UPGRADE_POWER_3);
        simpleItem(ModItems.UPGRADE_FORTUNE_1);
        simpleItem(ModItems.UPGRADE_FORTUNE_2);
        simpleItem(ModItems.UPGRADE_FORTUNE_3);
        simpleItem(ModItems.UPGRADE_AFTERBURN_1);
        simpleItem(ModItems.UPGRADE_AFTERBURN_2);
        simpleItem(ModItems.UPGRADE_AFTERBURN_3);
        simpleItem(ModItems.UPGRADE_OVERDRIVE_1);
        simpleItem(ModItems.UPGRADE_OVERDRIVE_2);
        simpleItem(ModItems.UPGRADE_OVERDRIVE_3);

        simpleItem(ModItems.STRAWBERRY);
        simpleItem(ModItems.INFINITE_WATER_500);
        simpleItem(ModItems.INFINITE_WATER_5000);

        simpleItem(ModItems.LIMESTONE);
        simpleItem(ModItems.SHELL_STEEL);
        simpleItem(ModItems.SHELL_COPPER);
        simpleItem(ModItems.SHELL_ALUMINUM);
        simpleItem(ModItems.SHELL_TITANIUM);
        simpleItem(ModItems.MALACHITE_CHUNK);
        simpleItem(ModItems.ILMENITE_CHUNK);
        simpleItem(ModItems.CRYOLITE_CHUNK);
        simpleItem(ModItems.CANNED_ASBESTOS);
        simpleItem(ModItems.CANNED_ASS);
        simpleItem(ModItems.CANNED_BARK);
        simpleItem(ModItems.CANNED_BEEF);
        simpleItem(ModItems.CANNED_BHOLE);
        simpleItem(ModItems.CANNED_CHEESE);
        simpleItem(ModItems.CANNED_CHINESE);
        simpleItem(ModItems.CANNED_DIESEL);
        simpleItem(ModItems.CANNED_FIST);
        simpleItem(ModItems.CANNED_FRIED);
        simpleItem(ModItems.CANNED_HOTDOGS);
        simpleItem(ModItems.CANNED_JIZZ);
        simpleItem(ModItems.CANNED_KEROSENE);
        simpleItem(ModItems.CANNED_LEFTOVERS);
        simpleItem(ModItems.CANNED_MILK);
        simpleItem(ModItems.CANNED_MYSTERY);
        simpleItem(ModItems.CANNED_NAPALM);
        simpleItem(ModItems.CANNED_OIL);
        simpleItem(ModItems.CANNED_PASHTET);
        simpleItem(ModItems.CANNED_PIZZA);
        simpleItem(ModItems.CANNED_RECURSION);
        simpleItem(ModItems.CANNED_SPAM);
        simpleItem(ModItems.CANNED_STEW);
        simpleItem(ModItems.CANNED_TOMATO);
        simpleItem(ModItems.CANNED_TUNA);
        simpleItem(ModItems.CANNED_TUBE);
        simpleItem(ModItems.CANNED_YOGURT);
        simpleItem(ModItems.BOLT_STEEL);
        simpleItem(ModItems.CAN_BEPIS);
        simpleItem(ModItems.CAN_BREEN);
        simpleItem(ModItems.CAN_CREATURE);
        simpleItem(ModItems.CAN_EMPTY);
        simpleItem(ModItems.CAN_KEY);
        // Zugsystem: coupling_tool, train (Meta-Texturen train.cargo_tram/_trailer)
        simpleItem(ModItems.COUPLING_TOOL);
        simpleItem(ModItems.TRAIN_CARGO_TRAM);
        simpleItem(ModItems.TRAIN_CARGO_TRAM_TRAILER);
        simpleItem(ModItems.CAN_LUNA);
        simpleItem(ModItems.CAN_MRSUGAR);
        simpleItem(ModItems.CAN_MUG);
        simpleItem(ModItems.CAN_OVERCHARGE);
        simpleItem(ModItems.CAN_REDBOMB);
        simpleItem(ModItems.CAN_SMART);

        simpleItem(ModItems.GAS_EMPTY);
        simpleItem(ModItems.DUCTTAPE);
        simpleItem(ModItems.HAZMAT_CLOTH);
        simpleItem(ModItems.HAZMAT_CLOTH_GREY);
        simpleItem(ModItems.HAZMAT_CLOTH_RED);
        simpleItem(ModItems.ASBESTOS_CLOTH);
        simpleItem(ModItems.GRENADE_NUC);
        simpleItem(ModItems.GRENADE_IF_HE);
        simpleItem(ModItems.GRENADE_IF_FIRE);
        simpleItem(ModItems.GRENADE_IF_SLIME);
        simpleItem(ModItems.GRENADE_IF);
        simpleItem(ModItems.BOLT_STEEL);
        simpleItem(ModItems.COIL_MAGNETIZED_TUNGSTEN_TORUS);
        simpleItem(ModItems.COIL_MAGNETIZED_TUNGSTEN);
        simpleItem(ModItems.COIL_COPPER_TORUS);
        simpleItem(ModItems.COIL_COPPER);
        simpleItem(ModItems.COIL_GOLD_TORUS);
        simpleItem(ModItems.COIL_GOLD);
        simpleItem(ModItems.COIL_ADVANCED_ALLOY_TORUS);
        simpleItem(ModItems.COIL_ADVANCED_ALLOY);
        simpleItem(ModItems.MOTOR_BISMUTH);
        simpleItem(ModItems.MOTOR_DESH);
        simpleItem(ModItems.MOTOR);
        simpleItem(ModItems.BATTERY_SCHRABIDIUM);
        simpleItem(ModItems.BATTERY_POTATO);
        // vI: Icons ohne Item-Modell (Missing-Model im Creative-Tab); Texturen 1:1 aus dem Original
        simpleItem(ModItems.CELL_SAS3);
        simpleItemModelByName("igniter", "trigger"); // Original: setTextureName("hbm:trigger")
        for (var pellet : java.util.List.of(ModItems.PELLET_RTG_DEPLETED_BISMUTH, ModItems.PELLET_RTG_DEPLETED_MERCURY,
                ModItems.PELLET_RTG_DEPLETED_NEPTUNIUM, ModItems.PELLET_RTG_DEPLETED_LEAD,
                ModItems.PELLET_RTG_DEPLETED_ZIRCONIUM, ModItems.PELLET_RTG_DEPLETED_NICKEL)) {
            simpleItem(pellet);
        }
        simpleItem(ModItems.BATTERY);
        simpleItem(ModItems.AIRSTRIKE_NUKE);
        simpleItem(ModItems.BATTERY_RED_CELL);
        simpleItem(ModItems.BATTERY_RED_CELL_6);
        simpleItem(ModItems.BATTERY_RED_CELL_24);
        simpleItem(ModItems.BATTERY_ADVANCED);
        simpleItem(ModItems.BATTERY_ADVANCED_CELL);
        simpleItem(ModItems.BATTERY_ADVANCED_CELL_4);
        simpleItem(ModItems.BATTERY_ADVANCED_CELL_12);
        simpleItem(ModItems.BATTERY_LITHIUM);
        simpleItem(ModItems.BATTERY_LITHIUM_CELL);
        simpleItem(ModItems.BATTERY_LITHIUM_CELL_3);
        simpleItem(ModItems.BATTERY_LITHIUM_CELL_6);
        simpleItem(ModItems.BATTERY_SCHRABIDIUM_CELL);
        simpleItem(ModItems.BATTERY_SCHRABIDIUM_CELL_2);
        simpleItem(ModItems.BATTERY_SCHRABIDIUM_CELL_4);
        simpleItem(ModItems.BATTERY_SPARK);
        simpleItem(ModItems.BATTERY_TRIXITE);
        simpleItem(ModItems.BATTERY_SPARK_CELL_6);
        simpleItem(ModItems.BATTERY_SPARK_CELL_25);
        simpleItem(ModItems.BATTERY_SPARK_CELL_100);
        simpleItem(ModItems.BATTERY_SPARK_CELL_1000);
        simpleItem(ModItems.BATTERY_SPARK_CELL_2500);
        simpleItem(ModItems.BATTERY_SPARK_CELL_10000);
        simpleItem(ModItems.BATTERY_SPARK_CELL_POWER);

        generateBatteryPackModels();

        simpleItem(ModItems.DEPTH_ORES_SCANNER);
        simpleItem(ModItems.ZIRCONIUM_SHARP);
        simpleItem(ModItems.BORAX);
        simpleItem(ModItems.CAPACITOR_BOARD);
        simpleItem(ModItems.CAPACITOR_TANTALUM);
        simpleItem(ModItems.BISMOID_CIRCUIT);
        simpleItem(ModItems.BISMOID_CHIP);
        simpleItem(ModItems.SILICON_CIRCUIT);
        simpleItem(ModItems.CONTROLLER_ADVANCED);
        simpleItem(ModItems.CONTROLLER);
        simpleItem(ModItems.CONTROLLER_CHASSIS);
        simpleItem(ModItems.QUANTUM_COMPUTER);
        simpleItem(ModItems.QUANTUM_CIRCUIT);
        simpleItem(ModItems.QUANTUM_CHIP);
        simpleItem(ModItems.INTEGRATED_CIRCUIT);
        simpleItem(ModItems.ADVANCED_CIRCUIT);
        simpleItem(ModItems.ANALOG_CIRCUIT);
        simpleItem(ModItems.VACUUM_TUBE);
        simpleItem(ModItems.UPGRADE_5G);
        simpleItem(ModItems.UPGRADE_SCREM);
        simpleItem(ModItems.CIRCUIT_NUMITRON);
        simpleItem(ModItems.CAPACITOR);
        simpleItem(ModItems.CENTRIFUGE_ELEMENT);
        simpleItem(ModItems.PCB);
        simpleItem(ModItems.ATOMIC_CLOCK);
        simpleItem(ModItems.MICROCHIP);

        simpleItem(ModItems.BATTLE_GEARS);
        simpleItem(ModItems.BATTLE_SENSOR);
        simpleItem(ModItems.BATTLE_CASING);
        simpleItem(ModItems.BATTLE_COUNTER);
        simpleItem(ModItems.BATTLE_MODULE);
        simpleItem(ModItems.METAL_ROD);
        simpleItem(ModItems.ROD_ZIRNOX_EMPTY);
        simpleItem(ModItems.ROD_ZIRNOX_LES_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_LES_FUEL_DEPLETED);
        simpleItem(ModItems.ROD_ZIRNOX_LITHIUM);
        simpleItem(ModItems.ROD_ZIRNOX_MOX_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_MOX_FUEL_DEPLETED);
        simpleItem(ModItems.ROD_ZIRNOX_NATURAL_URANIUM_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_PLUTONIUM_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_PLUTONIUM_FUEL_DEPLETED);
        simpleItem(ModItems.ROD_ZIRNOX_TH232);
        simpleItem(ModItems.ROD_ZIRNOX_THORIUM_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_THORIUM_FUEL_DEPLETED);
        simpleItem(ModItems.ROD_ZIRNOX_TRITIUM);
        simpleItem(ModItems.ROD_ZIRNOX_U233_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_U233_FUEL_DEPLETED);
        simpleItem(ModItems.ROD_ZIRNOX_U235_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_U235_FUEL_DEPLETED);
        simpleItem(ModItems.ROD_ZIRNOX_URANIUM_FUEL);
        simpleItem(ModItems.ROD_ZIRNOX_URANIUM_FUEL_DEPLETED);
        simpleItemModelByName("rod_zirnox_natural_uranium_fuel_depleted", "rod_zirnox_uranium_fuel_depleted");
        for (var dep : ModItems.PWR_FUEL_DEPLETED.values()) {
            simpleItemModelByName(dep.getId().getPath(), "pwr_fuel_depleted");
        }
        simpleItem(ModItems.ROD_ZIRNOX_ZFB_MOX);
        simpleItem(ModItems.ROD_ZIRNOX_ZFB_MOX_DEPLETED);

        simpleItem(ModItems.PWR_FUEL_MEU);
        simpleItem(ModItems.PWR_FUEL_MEU_HOT);
        simpleItem(ModItems.PWR_FUEL_HEU233);
        simpleItem(ModItems.PWR_FUEL_HEU233_HOT);
        simpleItem(ModItems.PWR_FUEL_HEU235);
        simpleItem(ModItems.PWR_FUEL_HEU235_HOT);
        simpleItem(ModItems.PWR_FUEL_MEN);
        simpleItem(ModItems.PWR_FUEL_MEN_HOT);
        simpleItem(ModItems.PWR_FUEL_HEN237);
        simpleItem(ModItems.PWR_FUEL_HEN237_HOT);
        simpleItem(ModItems.PWR_FUEL_MOX);
        simpleItem(ModItems.PWR_FUEL_MOX_HOT);
        simpleItem(ModItems.PWR_FUEL_MEP);
        simpleItem(ModItems.PWR_FUEL_MEP_HOT);
        simpleItem(ModItems.PWR_FUEL_HEP239);
        simpleItem(ModItems.PWR_FUEL_HEP239_HOT);
        simpleItem(ModItems.PWR_FUEL_HEP241);
        simpleItem(ModItems.PWR_FUEL_HEP241_HOT);
        simpleItem(ModItems.PWR_FUEL_MEA);
        simpleItem(ModItems.PWR_FUEL_MEA_HOT);
        simpleItem(ModItems.PWR_FUEL_HEA242);
        simpleItem(ModItems.PWR_FUEL_HEA242_HOT);
        simpleItem(ModItems.PWR_FUEL_HES326);
        simpleItem(ModItems.PWR_FUEL_HES326_HOT);
        simpleItem(ModItems.PWR_FUEL_HES327);
        simpleItem(ModItems.PWR_FUEL_HES327_HOT);
        simpleItem(ModItems.PWR_FUEL_BFB_AM_MIX);
        simpleItem(ModItems.PWR_FUEL_BFB_AM_MIX_HOT);
        simpleItem(ModItems.PWR_FUEL_BFB_PU241);
        simpleItem(ModItems.PWR_FUEL_BFB_PU241_HOT);
        // Watz-Pellets: alle Typen (Original {@code watz_pellet} / {@code watz_pellet_depleted} Meta 0-11),
        // Textur je Typ {@code watz_pellet_<typ>.png} bzw. {@code watz_pellet_depleted_<typ>.png}
        for (var sup : ModItems.WATZ_PELLET.values()) simpleItem(sup);
        for (var sup : ModItems.WATZ_PELLET_DEPLETED.values()) simpleItem(sup);
        // Brutstaebe rod_/rod_dual_/rod_quad_<typ> (Original-Texturen rod.<typ>.png usw.)
        for (var sup : ModItems.ROD.values()) simpleItem(sup);
        for (var sup : ModItems.ROD_DUAL.values()) simpleItem(sup);
        for (var sup : ModItems.ROD_QUAD.values()) simpleItem(sup);

        simpleItem(ModMaterialItems.get(ModMaterials.IRON, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.STEEL, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.GOLD, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.GUNMETAL, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.TITANIUM, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.GUNSTEEL, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.WEAPONSTEEL, MaterialShape.PLATE));
        simpleItem(ModItems.PLATE_KEVLAR);
        simpleItem(ModMaterialItems.get(ModMaterials.LEAD, MaterialShape.PLATE));
        simpleItem(ModItems.PLATE_MIXED);
        simpleItem(ModItems.PLATE_PAA);
        // insulator: jetzt plate_polymer (Materialplatte, Modell kommt von dort)
        simpleItem(ModMaterialItems.get(ModMaterials.SATURNITE, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.SCHRABIDIUM, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.ADVANCED_ALLOY, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.ALUMINUM, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.COPPER, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.BISMUTH, MaterialShape.PLATE));
        simpleItem(ModItems.PLATE_ARMOR_AJR);
        simpleItem(ModItems.PLATE_ARMOR_DNT);
        simpleItem(ModItems.PLATE_ARMOR_DNT_RUSTED);
        simpleItem(ModItems.PLATE_ARMOR_FAU);
        simpleItem(ModItems.PLATE_ARMOR_HEV);
        simpleItem(ModItems.PLATE_ARMOR_LUNAR);
        simpleItem(ModItems.PLATE_ARMOR_TITANIUM);
        simpleItem(ModItems.PLATE_CAST);
        simpleItem(ModItems.PLATE_CAST_ALT);
        simpleItem(ModMaterialItems.get(ModMaterials.BISMUTH, MaterialShape.PLATE_CAST));
        simpleItem(ModItems.PLATE_CAST_DARK);
        simpleItem(ModMaterialItems.get(ModMaterials.COMBINE_STEEL, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.DURA_STEEL, MaterialShape.PLATE));
        simpleItem(ModItems.PLATE_DALEKANIUM);
        simpleItem(ModMaterialItems.get(ModMaterials.DESH, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.DINEUTRONIUM, MaterialShape.PLATE));
        simpleItem(ModMaterialItems.get(ModMaterials.EUPHEMIUM, MaterialShape.PLATE));
        simpleItem(ModItems.PLATE_FUEL_MOX);
        simpleItem(ModItems.PLATE_FUEL_PU238BE);
        simpleItem(ModItems.PLATE_FUEL_PU239);
        simpleItem(ModItems.PLATE_FUEL_RA226BE);
        simpleItem(ModItems.PLATE_FUEL_SA326);
        simpleItem(ModItems.PLATE_FUEL_U233);
        simpleItem(ModItems.PLATE_FUEL_U235);
        withExistingParent(ModItems.WASTE_PLATE_U233.getId().getPath(), "item/generated").texture("layer0", modLoc("item/waste_plate_uranium"));
        withExistingParent(ModItems.WASTE_PLATE_U235.getId().getPath(), "item/generated").texture("layer0", modLoc("item/waste_plate_uranium"));
        withExistingParent(ModItems.WASTE_PLATE_PU239.getId().getPath(), "item/generated").texture("layer0", modLoc("item/waste_plate_mox"));
        rbmkPelletModels();

        // RBMK rods/pellets/lids - all use the original mod's own item textures (1:1 copies).
        for (RegistrySupplier<Item> rbmk : java.util.List.of(
                ModItems.RBMK_FUEL_DRX, ModItems.RBMK_FUEL_EMPTY, ModItems.RBMK_FUEL_TEST,
                ModItems.RBMK_FUEL_HEU235, ModItems.RBMK_FUEL_LEP, ModItems.RBMK_FUEL_HEP,
                ModItems.RBMK_FUEL_MOX,
                ModItems.RBMK_LID, ModItems.RBMK_LID_GLASS)) {
            withExistingParent(rbmk.getId().getPath(), "item/generated")
                    .texture("layer0", modLoc("item/" + rbmk.getId().getPath()));
        }

        // RBMK columns + autoloader + crane console: rendered in 3D via RBMKColumnItemRenderer (builtin/entity)
        java.util.List<dev.architectury.registry.registries.RegistrySupplier<net.minecraft.world.level.block.Block>> rbmkCustomItemBlocks = java.util.List.of(
            ModBlocks.RBMK_ROD, ModBlocks.RBMK_ROD_MOD, ModBlocks.RBMK_ROD_REASIM, ModBlocks.RBMK_ROD_REASIM_MOD,
            ModBlocks.RBMK_CONTROL, ModBlocks.RBMK_CONTROL_MOD, ModBlocks.RBMK_CONTROL_AUTO,
            ModBlocks.RBMK_CONTROL_REASIM, ModBlocks.RBMK_CONTROL_REASIM_AUTO,
            ModBlocks.RBMK_MODERATOR, ModBlocks.RBMK_ABSORBER, ModBlocks.RBMK_REFLECTOR,
            ModBlocks.RBMK_COOLER, ModBlocks.RBMK_BOILER, ModBlocks.RBMK_HEATER,
            ModBlocks.RBMK_OUTGASSER, ModBlocks.RBMK_STORAGE, ModBlocks.RBMK_BLANK,
            ModBlocks.RBMK_AUTOLOADER, ModBlocks.RBMK_CRANE_CONSOLE
        );
        for (var rb : rbmkCustomItemBlocks) {
            builtinEntityItem(rb.getId().getPath());
        }

        // Static 3D RBMK blocks (cubes & nmesh debris): item model inherits from block/rbmk/<name>
        for (var rb : java.util.List.of(
            ModBlocks.RBMK_STEAM_INLET, ModBlocks.RBMK_STEAM_OUTLET, ModBlocks.RBMK_LOADER,
            ModBlocks.RBMK_DEBRIS, ModBlocks.RBMK_DEBRIS_BURNING,
            ModBlocks.RBMK_DEBRIS_DIGAMMA, ModBlocks.RBMK_DEBRIS_RADIATING
        )) {
            withGeneratedBlockParent(rb.getId().getPath(), "block/rbmk/" + rb.getId().getPath());
        }

        // Простые блоки, чьи blockstates/модели переведены на датаген: item-модель = ссылка на блочную
        for (String n : java.util.List.of("block_slag", "emp", "ore_bedrock_mineral", "ore_bedrock_oil",
                "particle_test_block", "taint", "rbmk_corium")) {
            withGeneratedBlockParent(n, "block/" + n);
        }

        simpleItem(ModItems.STAMP_STONE_FLAT);
        simpleItem(ModItems.STAMP_STONE_PLATE);
        simpleItem(ModItems.STAMP_STONE_WIRE);
        simpleItem(ModItems.STAMP_STONE_CIRCUIT);
        simpleItem(ModItems.STAMP_IRON_FLAT);
        simpleItem(ModItems.STAMP_IRON_PLATE);
        simpleItem(ModItems.STAMP_IRON_WIRE);
        simpleItem(ModItems.STAMP_IRON_CIRCUIT);
        simpleItem(ModItems.STAMP_IRON_9);
        simpleItem(ModItems.STAMP_IRON_44);
        simpleItem(ModItems.STAMP_IRON_50);
        simpleItem(ModItems.STAMP_IRON_357);
        simpleItem(ModItems.STAMP_STEEL_FLAT);
        simpleItem(ModItems.STAMP_STEEL_PLATE);
        simpleItem(ModItems.STAMP_STEEL_WIRE);
        simpleItem(ModItems.STAMP_STEEL_CIRCUIT);
        simpleItem(ModItems.STAMP_TITANIUM_FLAT);
        simpleItem(ModItems.STAMP_TITANIUM_PLATE);
        simpleItem(ModItems.STAMP_TITANIUM_WIRE);
        simpleItem(ModItems.STAMP_TITANIUM_FLAT);
        simpleItem(ModItems.STAMP_TITANIUM_PLATE);
        simpleItem(ModItems.STAMP_TITANIUM_WIRE);
        simpleItem(ModItems.STAMP_TITANIUM_CIRCUIT);
        simpleItem(ModItems.STAMP_OBSIDIAN_FLAT);
        simpleItem(ModItems.STAMP_OBSIDIAN_PLATE);
        simpleItem(ModItems.STAMP_OBSIDIAN_WIRE);
        simpleItem(ModItems.STAMP_OBSIDIAN_CIRCUIT);
        simpleItem(ModItems.STAMP_DESH_FLAT);
        simpleItem(ModItems.STAMP_DESH_PLATE);
        simpleItem(ModItems.STAMP_DESH_WIRE);
        simpleItem(ModItems.STAMP_DESH_CIRCUIT);
        simpleItem(ModItems.STAMP_DESH_9);
        simpleItem(ModItems.STAMP_DESH_44);
        simpleItem(ModItems.STAMP_DESH_50);
        simpleItem(ModItems.STAMP_DESH_357);

        simpleItem(ModItems.COIL_TUNGSTEN);
        simpleItem(ModMaterialItems.get(ModMaterials.SILICON, MaterialShape.NUGGET));
        simpleItem(ModMaterialItems.get(ModMaterials.TANTALIUM, MaterialShape.NUGGET));
        simpleItem(ModMaterialItems.get(ModMaterials.SILICON, MaterialShape.BILLET));
        simpleItem(ModMaterialItems.get(ModMaterials.RED_COPPER, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.COPPER, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.TUNGSTEN, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.ALUMINIUM, MaterialShape.WIRE));
        simpleItem(ModItems.WIRE_FINE);
        simpleItem(ModMaterialItems.get(ModMaterials.SCHRABIDIUM, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.ADVANCED_ALLOY, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.GOLD, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.MAGNETIZED_TUNGSTEN, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.CARBON, MaterialShape.WIRE));
        // Дозарегистрированные провода (текстуры запечены из wire_fine.png оригинала).
        simpleItem(ModMaterialItems.get(ModMaterials.LEAD, MaterialShape.WIRE));
        simpleItem(ModMaterialItems.get(ModMaterials.ZIRCONIUM, MaterialShape.WIRE));
        // 4545/30 MAT_STEEL: стальной провод (текстура запечена по цветам MAT_STEEL).
        simpleItem(ModMaterialItems.get(ModMaterials.STEEL, MaterialShape.WIRE));
        // Провода без собственной текстуры в оригинале — используем общую wire_fine.png.
        simpleItemModelByName("wire_titanium", "wire_fine");
        simpleItemModelByName("wire_saturnite", "wire_fine");
        simpleItemModelByName("wire_combine_steel", "wire_fine");
        simpleItemModelByName("wire_iron", "wire_fine");
        simpleItem(ModItems.ALUMINUM_RAW);
        simpleItem(ModItems.BERYLLIUM_RAW);
        simpleItem(ModItems.RADIUM_RAW);
        simpleItem(ModItems.SALTPETER);
        simpleItem(ModItems.CRYOLITE);
        simpleItem(ModItems.MOLYSITE);
        simpleItem(ModItems.RAREEARTH_RAW);
        simpleItem(ModItems.POWDER_CHLOROCALCITE);
        simpleItem(ModItems.POWDER_SODIUM);

        // WeaponSpecial (Original ItemSword -> in der Hand gehalten)

        // Faehigkeitswerkzeuge und Schwerter (Original: ItemTool/ItemSword, isFull3D)
        // ItemChainsaw (ItemRenderChainsaw per BEWLR)
        getBuilder("chainsaw").parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"));
        handheldItem(ModItems.WAND_K);
        handheldItem(ModItems.STRUCTURE_SINGLE);
        handheldItem(ModItems.STRUCTURE_SOLID);
        handheldItem(ModItems.STRUCTURE_PATTERN);
        handheldItem(ModItems.STRUCTURE_RANDOMIZED);
        handheldItem(ModItems.STRUCTURE_RANDOMLY);
        handheldItem(ModItems.MYSTERYSHOVEL);
        // R5: Fluessigkeitsbehaelter (Pass 1/2 werden per ItemColor eingefaerbt)
        for (String e : new String[] { "fluid_tank_empty", "fluid_tank_lead_empty", "fluid_barrel_empty", "fluid_pack_empty", "disperser_canister_empty", "glyphid_gland_empty" })
            withExistingParent(e, "item/generated").texture("layer0", modLoc("item/" + e));
        for (String f : new String[] { "fluid_tank_full", "fluid_tank_lead_full", "fluid_barrel_full", "fluid_pack_full" })
            withExistingParent(f, "item/generated").texture("layer0", modLoc("item/" + f)).texture("layer1", modLoc("item/" + f + "_overlay"));
        withExistingParent("canister_full", "item/generated").texture("layer0", modLoc("item/canister_empty")).texture("layer1", modLoc("item/canister_full_overlay"));
        withExistingParent("gas_full", "item/generated").texture("layer0", modLoc("item/gas_empty")).texture("layer1", modLoc("item/gas_full_bottle")).texture("layer2", modLoc("item/gas_full_label"));
        withExistingParent("disperser_canister", "item/generated").texture("layer0", modLoc("item/disperser_canister")).texture("layer1", modLoc("item/disperser_canister_overlay"));
        withExistingParent("glyphid_gland", "item/generated").texture("layer0", modLoc("item/glyphid_gland")).texture("layer1", modLoc("item/glyphid_gland_overlay"));
        // R4: Lore-Buch (Seiten + eingefaerbter Einband + Titel), Holobaender, Coltan-Kompass, Werkzeugkiste
        withExistingParent("book_lore", "item/generated").texture("layer0", modLoc("item/book_lore")).texture("layer1", modLoc("item/book_lore_cover")).texture("layer2", modLoc("item/book_lore_title"));
        withExistingParent("holotape_image_digamma", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_restored", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_fe_hall", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_fe_corridor", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_fe_server", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_feh_dome", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_feh_boat", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_feh_lsc", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_f3_rc", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_f3_iv", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_f3_wm", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_nv_crater", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_nv_divide", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_nv_bm", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_o_1", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_o_2", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_o_3", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        withExistingParent("holotape_image_challenge", "item/generated").texture("layer0", modLoc("item/holotape_image"));
        {
            var coltass = withExistingParent("coltan_tool", "item/generated").texture("layer0", modLoc("item/coltan_tool/coltan_tool_00"));
            for (int i = 1; i < 32; i++) {
                String n = String.format("coltan_tool/coltan_tool_%02d", i);
                withExistingParent("item/" + n, "item/generated").texture("layer0", modLoc("item/" + n)); // vI: "item/" noetig, sonst models/coltan_tool/
                coltass.override().predicate(modLoc("angle"), i / 32F - 0.001F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/" + n))).end();
            }
        }
        withExistingParent("toolbox_open", "item/generated").texture("layer0", modLoc("item/toolbox")).texture("layer1", modLoc("item/toolbox_open"));
        withExistingParent("toolbox", "item/generated").texture("layer0", modLoc("item/toolbox"))
                .override().predicate(modLoc("open"), 1F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/toolbox_open"))).end();
        // Original ItemAmmoArty#getIconIndex: Frachtgranate mit Ladung = ammo_arty_cargo_full
        withExistingParent("ammo_arty_cargo_full", "item/generated").texture("layer0", modLoc("item/ammo_arty_cargo_full"));
        withExistingParent("ammo_arty_cargo", "item/generated").texture("layer0", modLoc("item/ammo_arty_cargo"))
                .override().predicate(modLoc("cargo"), 1F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/ammo_arty_cargo_full"))).end();
        handheldItem(ModItems.SCHRABIDIUM_SWORD);
        handheldItem(ModItems.SCHRABIDIUM_PICKAXE);
        handheldItem(ModItems.SCHRABIDIUM_AXE);
        handheldItem(ModItems.SCHRABIDIUM_SHOVEL);
        handheldItem(ModItems.SCHRABIDIUM_HOE);
        handheldItem(ModItems.TITANIUM_SWORD);
        handheldItem(ModItems.TITANIUM_PICKAXE);
        handheldItem(ModItems.TITANIUM_AXE);
        handheldItem(ModItems.TITANIUM_SHOVEL);
        handheldItem(ModItems.TITANIUM_HOE);
        handheldItem(ModItems.STEEL_SWORD);
        handheldItem(ModItems.STEEL_PICKAXE);
        handheldItem(ModItems.STEEL_AXE);
        handheldItem(ModItems.STEEL_SHOVEL);
        handheldItem(ModItems.STEEL_HOE);
        handheldItem(ModItems.ALLOY_SWORD);
        handheldItem(ModItems.ALLOY_PICKAXE);
        handheldItem(ModItems.ALLOY_AXE);
        handheldItem(ModItems.ALLOY_SHOVEL);
        handheldItem(ModItems.ALLOY_HOE);
        handheldItem(ModItems.CMB_SWORD);
        handheldItem(ModItems.CMB_PICKAXE);
        handheldItem(ModItems.CMB_AXE);
        handheldItem(ModItems.CMB_SHOVEL);
        handheldItem(ModItems.CMB_HOE);
        handheldItem(ModItems.ELEC_SWORD);
        handheldItem(ModItems.ELEC_PICKAXE);
        handheldItem(ModItems.ELEC_AXE);
        handheldItem(ModItems.ELEC_SHOVEL);
        handheldItem(ModItems.DESH_SWORD);
        handheldItem(ModItems.DESH_PICKAXE);
        handheldItem(ModItems.DESH_AXE);
        handheldItem(ModItems.DESH_SHOVEL);
        handheldItem(ModItems.DESH_HOE);
        handheldItem(ModItems.COBALT_SWORD);
        handheldItem(ModItems.COBALT_PICKAXE);
        handheldItem(ModItems.COBALT_AXE);
        handheldItem(ModItems.COBALT_SHOVEL);
        handheldItem(ModItems.COBALT_HOE);
        handheldItem(ModItems.COBALT_DECORATED_SWORD);
        handheldItem(ModItems.COBALT_DECORATED_PICKAXE);
        handheldItem(ModItems.COBALT_DECORATED_AXE);
        handheldItem(ModItems.COBALT_DECORATED_SHOVEL);
        handheldItem(ModItems.COBALT_DECORATED_HOE);
        handheldItem(ModItems.STARMETAL_SWORD);
        handheldItem(ModItems.STARMETAL_PICKAXE);
        handheldItem(ModItems.STARMETAL_AXE);
        handheldItem(ModItems.STARMETAL_SHOVEL);
        handheldItem(ModItems.STARMETAL_HOE);
        handheldItem(ModItems.CENTRI_STICK);
        handheldItem(ModItems.SMASHING_HAMMER);
        handheldItem(ModItems.BISMUTH_PICKAXE);
        handheldItem(ModItems.BISMUTH_AXE);
        handheldItem(ModItems.VOLCANIC_PICKAXE);
        handheldItem(ModItems.VOLCANIC_AXE);
        handheldItem(ModItems.CHLOROPHYTE_PICKAXE);
        handheldItem(ModItems.CHLOROPHYTE_AXE);
        handheldItem(ModItems.MESE_PICKAXE);
        handheldItem(ModItems.MESE_AXE);
        handheldItem(ModItems.DNT_SWORD);
        handheldItem(ModItems.DWARVEN_PICKAXE);
        handheldItem(ModItems.CROWBAR);
        legacyRendererItem("mese_gavel", modLoc("item/mese_gavel")); // ItemRenderGavel
        handheldItem(ModItems.WEAPON_PIPE_LEAD);
        handheldItem(ModItems.REER_GRAAR);
        legacyRendererItem("redstone_sword", modLoc("item/redstone_sword")); // ItemRenderRedstoneSword
        legacyRendererItem("big_sword", modLoc("item/big_sword")); // ItemRenderBigSword
        // ingot_steel_dusted Meta 1-9 (gleiche Textur wie Meta 0)
        for (var dusted : ModItems.STEEL_DUSTED_INGOTS) {
            withExistingParent(dusted.getId().getPath(), "item/generated").texture("layer0", modLoc("item/ingot/ingot_steel_dusted"));
        }
        handheldItem(ModItems.MATCHSTICK);
        handheldItem(ModItems.BALEFIRE_AND_STEEL);
        // Restport: Meta-1-Varianten (ItemAmmoContainer altIcon, ItemClayTablet gleiche Textur)
        withExistingParent("ammo_container_1", "item/generated").texture("layer0", modLoc("item/ammo_container_alt"));
        withExistingParent("clay_tablet_1", "item/generated").texture("layer0", modLoc("item/clay_tablet"));
        // setFull3D() im Original
        handheldItem(ModItems.DESIGNATOR_ARTY_RANGE);
        handheldItem(ModItems.MARSHMALLOW);
        handheldItem(ModItems.MARSHMALLOW_ROASTED);
        handheldItem(ModItems.BISMUTH_TOOL);
        handheldItem(ModItems.WAND_D);
        handheldItem(ModItems.STRUCTURE_CUSTOMMACHINE);
        // Alexandrit: Frame = Blocklicht (Eigenschaft hbm_m:light, 16 Stufen)
        {
            var alex = withExistingParent("gem_alexandrite", "item/generated").texture("layer0", modLoc("item/alexandrite/gem_alexandrite_0"));
            for (int i = 1; i < 16; i++) {
                // vI: wie Polaroid - ohne "item/" landete das Modell in models/alexandrite/ (Overrides ins Leere)
                withExistingParent("item/alexandrite/gem_alexandrite_" + i, "item/generated").texture("layer0", modLoc("item/alexandrite/gem_alexandrite_" + i));
                alex.override().predicate(modLoc("light"), i / 15F - 0.01F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/alexandrite/gem_alexandrite_" + i))).end();
            }
        }
        handheldItem(ModItems.ROD_OF_DISCORD);
        // Polaroid/Glitch: Bild nach MainRegistry.polaroidID (Eigenschaft hbm_m:polaroid = id / 18)
        for (String base : new String[] { "polaroid", "glitch" }) {
            var model = withExistingParent(base, "item/generated").texture("layer0", modLoc("item/polaroid/" + base + "_1"));
            for (int i = 2; i <= 18; i++) {
                // vI: Pfad mit "/" wird nicht unter item/ eingeordnet -> landete in models/polaroid/ (Overrides ins Leere)
                withExistingParent("item/polaroid/" + base + "_" + i, "item/generated").texture("layer0", modLoc("item/polaroid/" + base + "_" + i));
                model.override().predicate(modLoc("polaroid"), i / 18F - 0.01F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/polaroid/" + base + "_" + i))).end();
            }
        }
        handheldItem(ModItems.HAND_DRILL);
        handheldItem(ModItems.HAND_DRILL_DESH);
        // Pipetten: Pass 0 Koerper, Pass 1 Fluessigkeitsfarbe; leer -> pipette_empty (Eigenschaft hbm_m:filled)
        for (var pip : java.util.List.of(ModItems.PIPETTE, ModItems.PIPETTE_BORON, ModItems.PIPETTE_LABORATORY)) {
            String n = pip.getId().getPath();
            String overlay = pip == ModItems.PIPETTE_LABORATORY ? "item/pipette_laboratory_overlay" : "item/pipette_overlay";
            withExistingParent(n, "item/generated").texture("layer0", modLoc("item/" + n)).texture("layer1", modLoc("item/pipette_empty"))
                    .override().predicate(modLoc("filled"), 0.5F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/" + n + "_filled"))).end();
            withExistingParent(n + "_filled", "item/generated").texture("layer0", modLoc("item/" + n)).texture("layer1", modLoc(overlay));
        }
        simpleItem(ModItems.UPGRADE_SMELTER);
        simpleItem(ModItems.UPGRADE_SHREDDER);
        simpleItem(ModItems.UPGRADE_CENTRIFUGE);
        simpleItem(ModItems.UPGRADE_CRYSTALLIZER);
        simpleItem(ModItems.UPGRADE_NULLIFIER);
        simpleItem(ModItems.UPGRADE_GC_SPEED);
        handheldItem(ModItems.BLOWTORCH);
        handheldItem(ModItems.ACETYLENE_TORCH);
        handheldItem(ModItems.WRENCH_ARCHINEER);
        handheldItem(ModItems.SCHRABIDIUM_HAMMER);
        handheldItem(ModItems.ULLAPOOL_CABER);
        handheldItem(ModItems.BOTTLE_OPENER);
        handheldItem(ModItems.WRENCH_FLIPPED);
        handheldItem(ModItems.MEMESPOON);
        // ItemRenderGavel / ItemRenderShim: 3D in Hand und am Boden, Inventar flach
        legacyRendererItem("wood_gavel", modLoc("item/wood_gavel"));
        legacyRendererItem("lead_gavel", modLoc("item/lead_gavel"));
        legacyRendererItem("diamond_gavel", modLoc("item/diamond_gavel"));
        legacyRendererItem("stopsign", modLoc("item/stopsign"));
        legacyRendererItem("sopsign", modLoc("item/sopsign"));
        legacyRendererItem("chernobylsign", modLoc("item/chernobylsign"));
        legacyRendererItem("shimmer_sledge", modLoc("item/shimmer_sledge_original"));
        legacyRendererItem("shimmer_axe", modLoc("item/shimmer_axe"));
        withExistingParent("pch", "item/handheld").texture("layer0", modLoc("item/schrabidium_hammer"));

        trimmedArmorItem(ModItems.ALLOY_HELMET);
        trimmedArmorItem(ModItems.ALLOY_PLATE);
        trimmedArmorItem(ModItems.ALLOY_LEGS);
        trimmedArmorItem(ModItems.ALLOY_BOOTS);
        trimmedArmorItem(ModItems.TITANIUM_HELMET);
        trimmedArmorItem(ModItems.TITANIUM_PLATE);
        trimmedArmorItem(ModItems.TITANIUM_LEGS);
        trimmedArmorItem(ModItems.TITANIUM_BOOTS);
        trimmedArmorItem(ModItems.SECURITY_HELMET);
        trimmedArmorItem(ModItems.SECURITY_PLATE);
        trimmedArmorItem(ModItems.SECURITY_LEGS);
        trimmedArmorItem(ModItems.SECURITY_BOOTS);
        trimmedArmorItem(ModItems.ASBESTOS_HELMET);
        trimmedArmorItem(ModItems.ASBESTOS_PLATE);
        trimmedArmorItem(ModItems.ASBESTOS_LEGS);
        trimmedArmorItem(ModItems.ASBESTOS_BOOTS);
        trimmedArmorItem(ModItems.STEEL_HELMET);
        trimmedArmorItem(ModItems.STEEL_PLATE);
        trimmedArmorItem(ModItems.STEEL_LEGS);
        trimmedArmorItem(ModItems.STEEL_BOOTS);
        trimmedArmorItem(ModItems.PAA_PLATE);
        trimmedArmorItem(ModItems.PAA_LEGS);
        trimmedArmorItem(ModItems.PAA_BOOTS);
        trimmedArmorItem(ModItems.LIQUIDATOR_HELMET);
        trimmedArmorItem(ModItems.LIQUIDATOR_PLATE);
        trimmedArmorItem(ModItems.LIQUIDATOR_LEGS);
        trimmedArmorItem(ModItems.LIQUIDATOR_BOOTS);
        // Жёлтый костюм химзащиты переехал на OBJ-модели (src/main/resources), trimmed-иконки удалены.
        trimmedArmorItem(ModItems.STARMETAL_HELMET);
        trimmedArmorItem(ModItems.STARMETAL_PLATE);
        trimmedArmorItem(ModItems.STARMETAL_LEGS);
        trimmedArmorItem(ModItems.STARMETAL_BOOTS);
        trimmedArmorItem(ModItems.COBALT_HELMET);
        trimmedArmorItem(ModItems.COBALT_PLATE);
        trimmedArmorItem(ModItems.COBALT_LEGS);
        trimmedArmorItem(ModItems.COBALT_BOOTS);

        evenSimplerBlockItem(ModBlocks.REINFORCED_STONE_STAIRS);
        evenSimplerBlockItem(ModBlocks.REINFORCED_STONE_SLAB);

        evenSimplerBlockItem(ModBlocks.CONCRETE_HAZARD_STAIRS);
        evenSimplerBlockItem(ModBlocks.CONCRETE_HAZARD_SLAB);
        simpleBlockItem(ModBlocks.DOOR_BUNKER);
        simpleBlockItem(ModBlocks.DOOR_OFFICE);
        simpleBlockItem(ModBlocks.METAL_DOOR);
        simpleItem(ModItems.GRENADEHE);
        simpleItem(ModItems.GRENADEFIRE);


        ModBlocks.getAnvilBlocks().forEach(this::blockItemFromBlockModelMachine);
        
        // Регистрация моделей предметов для машин с кастомными 3D моделями
        blockItemFromBlockModelMachine(ModBlocks.PRESS);
        withExistingParent("blast_furnace", modLoc("block/machines/blast_furnace")); // legacy 1x1x1 orientable cube
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_BLAST_FURNACE);
        blockItemFromBlockModelMachine(ModBlocks.PA_DETECTOR);
        blockItemFromBlockModelMachine(ModBlocks.WOOD_BURNER);
        blockItemFromBlockModelMachine(ModBlocks.CHEMICAL_PLANT);
        blockItemFromBlockModelMachine(ModBlocks.CRUCIBLE);
        blockItemFromBlockModelMachine(ModBlocks.FOUNDRY_BASIN);
        blockItemFromBlockModelMachine(ModBlocks.FOUNDRY_CHANNEL, "foundry_channel_inventory");
        blockItemFromBlockModelMachine(ModBlocks.FOUNDRY_MOLD);
        blockItemFromBlockModelMachine(ModBlocks.FOUNDRY_TANK);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_CENTRIFUGE);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_GASCENT);
        // Газовые блоки: blockstate = invisible_gas, поэтому item-модель делаем прямо
        // из block-текстуры (в 1.7.10 предмет был в machineTab и рендерился текстурой газа).
        // Die Gasbloecke selbst sind unsichtbar, ihr Item braucht darum ein eigenes flaches Modell.
        for (var gas : java.util.List.of(
                ModBlocks.GAS_ASBESTOS, ModBlocks.GAS_COAL, ModBlocks.GAS_EXPLOSIVE,
                ModBlocks.GAS_FLAMMABLE, ModBlocks.GAS_MELTDOWN, ModBlocks.GAS_MONOXIDE,
                ModBlocks.GAS_RADON, ModBlocks.GAS_RADON_DENSE, ModBlocks.GAS_RADON_TOMB)) {
            String name = gas.getId().getPath();
            withExistingParent(name, "item/generated").texture("layer0", modLoc("block/" + name));
        }
        blockItemFromBlockModelMachine(ModBlocks.CRYSTALLIZER, "crystallizer_item");
        blockItemFromBlockModelMachine(ModBlocks.BREEDER);
        blockItemFromBlockModelMachine(ModBlocks.HYDRAULIC_FRACKINING_TOWER);
        blockItemFromBlockModelMachine(ModBlocks.COOLING_TOWER);
        blockItemFromBlockModelMachine(ModBlocks.TOWER_SMALL);
        blockItemFromBlockModelMachine(ModBlocks.CYCLOTRON);

        // ─── Cast / Welded Plates ─────────────────────────────────────────────
        withExistingParent(ModMaterialItems.get(ModMaterials.IRON, MaterialShape.PLATE_CAST).getId().getPath(),       "item/generated").texture("layer0", modLoc("block/plate_cast_iron"));
        withExistingParent(ModMaterialItems.get(ModMaterials.STEEL, MaterialShape.PLATE_CAST).getId().getPath(),      "item/generated").texture("layer0", modLoc("block/plate_cast_steel"));
        withExistingParent(ModMaterialItems.get(ModMaterials.COPPER, MaterialShape.PLATE_CAST).getId().getPath(),     "item/generated").texture("layer0", modLoc("block/plate_cast_copper"));
        withExistingParent(ModMaterialItems.get(ModMaterials.GOLD, MaterialShape.PLATE_CAST).getId().getPath(),       "item/generated").texture("layer0", modLoc("block/plate_cast_gold"));
        withExistingParent(ModMaterialItems.get(ModMaterials.TITANIUM, MaterialShape.PLATE_CAST).getId().getPath(),   "item/generated").texture("layer0", modLoc("block/plate_cast_titanium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.ALUMINIUM, MaterialShape.PLATE_CAST).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_cast_aluminium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.TUNGSTEN, MaterialShape.PLATE_CAST).getId().getPath(),   "item/generated").texture("layer0", modLoc("block/plate_cast_tungsten"));
        withExistingParent(ModMaterialItems.get(ModMaterials.ZIRCONIUM, MaterialShape.PLATE_CAST).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_cast_zirconium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.OSMIRIDIUM, MaterialShape.PLATE_CAST).getId().getPath(), "item/generated").texture("layer0", modLoc("block/plate_cast_osmiridium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.ALLOY, MaterialShape.PLATE_CAST).getId().getPath(),      "item/generated").texture("layer0", modLoc("block/plate_cast_alloy"));
        withExistingParent(ModMaterialItems.get(ModMaterials.DURA_STEEL, MaterialShape.PLATE_CAST).getId().getPath(), "item/generated").texture("layer0", modLoc("block/plate_cast_dura_steel"));
        withExistingParent(ModMaterialItems.get(ModMaterials.DESH, MaterialShape.PLATE_CAST).getId().getPath(),       "item/generated").texture("layer0", modLoc("block/plate_cast_desh"));
        withExistingParent(ModMaterialItems.get(ModMaterials.STAR_METAL, MaterialShape.PLATE_CAST).getId().getPath(), "item/generated").texture("layer0", modLoc("block/plate_cast_star_metal"));
        withExistingParent(ModMaterialItems.get(ModMaterials.TCALLOY, MaterialShape.PLATE_CAST).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_cast_tcalloy"));
        withExistingParent(ModMaterialItems.get(ModMaterials.CDALLOY, MaterialShape.PLATE_CAST).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_cast_cdalloy"));
        withExistingParent(ModMaterialItems.get(ModMaterials.CMB, MaterialShape.PLATE_CAST).getId().getPath(),        "item/generated").texture("layer0", modLoc("block/plate_cast_cmb"));
        withExistingParent(ModMaterialItems.get(ModMaterials.SCHRABIDIUM, MaterialShape.PLATE_CAST).getId().getPath(),"item/generated").texture("layer0", modLoc("block/plate_cast_schrabidium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.BBRONZE, MaterialShape.PLATE_CAST).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_cast_bbronze"));
        withExistingParent(ModMaterialItems.get(ModMaterials.ABRONZE, MaterialShape.PLATE_CAST).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_cast_abronze"));
        withExistingParent(ModMaterialItems.get(ModMaterials.SATURNITE, MaterialShape.PLATE_CAST).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_cast_saturnite"));
        // Дозарегистрированные материалы PLATE_CAST (текстуры запечены из plate_cast.png оригинала).
        withExistingParent(ModMaterialItems.get(ModMaterials.SCHRABIDATE, MaterialShape.PLATE_CAST).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_cast_schrabidate"));
        withExistingParent(ModMaterialItems.get(ModMaterials.LEAD, MaterialShape.PLATE_CAST).getId().getPath(),         "item/generated").texture("layer0", modLoc("block/plate_cast_lead"));
        withExistingParent(ModMaterialItems.get(ModMaterials.FERROURANIUM, MaterialShape.PLATE_CAST).getId().getPath(), "item/generated").texture("layer0", modLoc("block/plate_cast_ferrouranium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.WEAPONSTEEL, MaterialShape.PLATE_CAST).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_cast_weaponsteel"));
        withExistingParent(ModMaterialItems.get(ModMaterials.DEMOMAT, MaterialShape.PLATE_CAST).getId().getPath(),      "item/generated").texture("layer0", modLoc("block/plate_cast_demomat"));
        withExistingParent(ModMaterialItems.get(ModMaterials.IRON, MaterialShape.PLATE_WELDED).getId().getPath(),       "item/generated").texture("layer0", modLoc("block/plate_welded_iron"));
        withExistingParent(ModMaterialItems.get(ModMaterials.STEEL, MaterialShape.PLATE_WELDED).getId().getPath(),      "item/generated").texture("layer0", modLoc("block/plate_welded_steel"));
        withExistingParent(ModMaterialItems.get(ModMaterials.COPPER, MaterialShape.PLATE_WELDED).getId().getPath(),     "item/generated").texture("layer0", modLoc("block/plate_welded_copper"));
        withExistingParent(ModMaterialItems.get(ModMaterials.TITANIUM, MaterialShape.PLATE_WELDED).getId().getPath(),   "item/generated").texture("layer0", modLoc("block/plate_welded_titanium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.ALUMINIUM, MaterialShape.PLATE_WELDED).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_welded_aluminium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.TUNGSTEN, MaterialShape.PLATE_WELDED).getId().getPath(),   "item/generated").texture("layer0", modLoc("block/plate_welded_tungsten"));
        withExistingParent(ModMaterialItems.get(ModMaterials.ZIRCONIUM, MaterialShape.PLATE_WELDED).getId().getPath(),  "item/generated").texture("layer0", modLoc("block/plate_welded_zirconium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.OSMIRIDIUM, MaterialShape.PLATE_WELDED).getId().getPath(), "item/generated").texture("layer0", modLoc("block/plate_welded_osmiridium"));
        withExistingParent(ModMaterialItems.get(ModMaterials.TCALLOY, MaterialShape.PLATE_WELDED).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_welded_tcalloy"));
        withExistingParent(ModMaterialItems.get(ModMaterials.CDALLOY, MaterialShape.PLATE_WELDED).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_welded_cdalloy"));
        withExistingParent(ModMaterialItems.get(ModMaterials.CMB, MaterialShape.PLATE_WELDED).getId().getPath(),        "item/generated").texture("layer0", modLoc("block/plate_welded_cmb"));
        withExistingParent(ModMaterialItems.get(ModMaterials.DEMOMAT, MaterialShape.PLATE_WELDED).getId().getPath(),    "item/generated").texture("layer0", modLoc("block/plate_welded_demomat"));
        // Cyclotron particle parts
        withExistingParent(ModItems.PART_LITHIUM.getId().getPath(),   "item/generated").texture("layer0", modLoc("item/ingot/part_lithium"));
        withExistingParent(ModItems.PART_BERYLLIUM.getId().getPath(), "item/generated").texture("layer0", modLoc("item/ingot/part_beryllium"));
        withExistingParent(ModItems.PART_CARBON.getId().getPath(),    "item/generated").texture("layer0", modLoc("item/ingot/part_carbon"));
        withExistingParent(ModItems.PART_COPPER.getId().getPath(),    "item/generated").texture("layer0", modLoc("item/ingot/part_copper"));
        withExistingParent(ModItems.PART_PLUTONIUM.getId().getPath(), "item/generated").texture("layer0", modLoc("item/ingot/part_plutonium"));
        blockItemFromBlockModelMachine(ModBlocks.ZIRNOX);
        blockItemFromBlockModelMachine(ModBlocks.ARC_WELDER);
        blockItemFromBlockModelMachine(ModBlocks.PUNCH_LASER);
        blockItemFromBlockModelMachine(ModBlocks.SOLDERING_STATION);
        blockItemFromBlockModelMachine(ModBlocks.MIXER);
        blockItemFromBlockModelMachine(ModBlocks.DERRICK);
        blockItemFromBlockModelMachine(ModBlocks.RBMK_CONSOLE);
        blockItemFromBlockModelMachine(ModBlocks.FLARE_STACK);
        blockItemFromBlockModelMachine(ModBlocks.PUMPJACK);
        withExistingParent("radar", modLoc("item/radar_anim")); // animiertes Item (AnimatedMachineItemRenderer)
        withExistingParent("large_radar", modLoc("item/large_radar_anim")); // Audit 7: animiertes Item (AnimatedMachineItemRenderer)
        blockItemFromBlockModelMachine(ModBlocks.RADAR_SCREEN);
        blockItemFromBlockModelMachine(ModBlocks.CRACKING_TOWER);
        blockItemFromBlockModelMachine(ModBlocks.FRACTION_TOWER);
        blockItemFromBlockModelMachine(ModBlocks.MINING_DRILL);
        blockItemFromBlockModelMachine(ModBlocks.FEL);
        blockItemFromBlockModelMachine(ModBlocks.SILEX);
        builtinEntityItem("machine_precass"); // BEWLR PrecAssItemRenderer: фрейм из reference + 4 манипулятора как в 1.7.10
blockItemFromBlockModelMachine(ModBlocks.MACHINE_ASSEMBLER);
        blockItemFromBlockModelMachine(ModBlocks.ADVANCED_ASSEMBLY_MACHINE);
        // fluid_tank: item-модель НЕ датагенится — см. assets/hbm_m/models/item/fluid_tank.json
        // (main/resources): parent "builtin/entity" как сырая строка, датаген её выдать не может.
        blockItemFromBlockModelMachine(ModBlocks.BAT9000);
        blockItemFromBlockModelMachine(ModBlocks.LAUNCH_PAD);
        blockItemFromBlockModelMachine(ModBlocks.LAUNCH_PAD_LARGE);
        blockItemFromBlockModelMachine(ModBlocks.MOBILE_LAUNCH_PAD);
        // Der Topol-M-Werfer wird nur vom TESR gezeichnet, sein Item bekommt ein flaches Symbol.
        withExistingParent("topol_launch_pad", "item/generated").texture("layer0", modLoc("block/topol_launch_pad"));
        withExistingParent("pantsir_s1", "item/generated").texture("layer0", modLoc("block/pantsir_s1"));
        withExistingParent("ka52", "item/generated").texture("layer0", modLoc("item/ka52"));
        withExistingParent("ah64", "item/generated").texture("layer0", modLoc("item/ah64"));
        withExistingParent("su47", "item/generated").texture("layer0", modLoc("item/su47"));
        withExistingParent("leopard2a8", "item/generated").texture("layer0", modLoc("item/leopard2a8"));
        withExistingParent("nasams3_radar", "item/generated").texture("layer0", modLoc("item/nasams3_radar"));
        withExistingParent("nasams3_launcher", "item/generated").texture("layer0", modLoc("item/nasams3_launcher"));
        withExistingParent("desert_defender", "item/generated").texture("layer0", modLoc("item/desert_defender"));
        withExistingParent("mobile_radar_command_vehicle", "item/generated").texture("layer0", modLoc("item/mobile_radar_command_vehicle"));
        blockItemFromBlockModelMachine(ModBlocks.LAUNCH_PAD_RUSTED);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_FAT_MAN);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_THIN_MAN);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_GADGET);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_BOY);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_MIKE);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_TSAR);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_FLEIJA);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_PROTOTYPE);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_N2);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_SOLINIUM);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_FSTBMB);
        blockItemFromBlockModelBomb(ModBlocks.NUKE_CUSTOM);
        blockItemFromBlockModelBomb(ModBlocks.BOMB_MULTI);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_BATTERY_SOCKET);
        blockItemFromBlockModelMachine(ModBlocks.INDUSTRIAL_BOILER);
        blockItemFromBlockModelMachine(ModBlocks.HEATING_OVEN);
        blockItemFromBlockModelMachine(ModBlocks.SOLAR_BOILER);
        blockItemFromBlockModelMachine(ModBlocks.SOLAR_MIRROR);
        blockItemFromBlockModelMachine(ModBlocks.WATZ_POWERPLANT);
        blockItemFromBlockModelMachine(ModBlocks.HYDROTREATER);
        blockItemFromBlockModelMachine(ModBlocks.CATALYTIC_REFORMER);
        blockItemFromBlockModelMachine(ModBlocks.DEUTERIUM_TOWER);
        blockItemFromBlockModelMachine(ModBlocks.CHEMICAL_FACTORY);
        withGeneratedBlockParent("steam_turbine", "block/machines/steam_turbine");
        blockItemFromBlockModelMachine(ModBlocks.LIQUEFACTOR);
        blockItemFromBlockModelMachine(ModBlocks.CORE_EMITTER);
        blockItemFromBlockModelMachine(ModBlocks.CORE_INJECTOR);
        blockItemFromBlockModelMachine(ModBlocks.CORE_RECEIVER);
        blockItemFromBlockModelMachine(ModBlocks.VACUUM_DISTILL, "vacuum_distill_item"); // vI: Blockmodell leer (BER), Item braucht OBJ mit Material
        blockItemFromBlockModelMachine(ModBlocks.TURBOFAN);
        withExistingParent("industrial_turbine", modLoc("item/industrial_turbine_anim")); // Audit 7: animiertes Item (AnimatedMachineItemRenderer)
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_CHUNGUS, "chungus");
        blockItemFromBlockModelMachine(ModBlocks.SUBSTATION);
        blockItemFromBlockModelMachine(ModBlocks.RADIO_TELEX);
        blockItemFromBlockModelMachine(ModBlocks.NETWORK_SEPARATOR);
        blockItemFromBlockModelMachine(ModBlocks.FLOW_CONTROL_PUMP);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_DRAIN, "drain");
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_ROCKMILL);
        withExistingParent("dfc_core", "item/generated").texture("layer0", modLoc("block/dfc_core"));

        // --- WIP Machines (3D OBJ models) ---
        blockItemFromBlockModelMachine(ModBlocks.AMMO_PRESS);
        blockItemFromBlockModelMachine(ModBlocks.ANNIHILATOR);
        blockItemFromBlockModelMachine(ModBlocks.ARC_FURNACE);
        blockItemFromBlockModelMachine(ModBlocks.ASSEMBLY_FACTORY);
        withExistingParent("autosaw", modLoc("item/autosaw_anim")); // Audit 7: animiertes Item (AnimatedMachineItemRenderer)
        blockItemFromBlockModelMachine(ModBlocks.BEAMLINE);
        blockItemFromBlockModelMachine(ModBlocks.BOILER);
        withExistingParent(ModBlocks.PUMP_STEAM.getId().getPath(),
                modLoc("item/" + ModBlocks.PUMP_STEAM.getId().getPath() + "_anim")); // Audit 7: animiertes Item (RenderPump#ItemRenderBase, AnimatedMachineItemRenderer)
        withExistingParent(ModBlocks.PUMP_ELECTRIC.getId().getPath(),
                modLoc("item/" + ModBlocks.PUMP_ELECTRIC.getId().getPath() + "_anim")); // Audit 7: animiertes Item (RenderPump#ItemRenderBase, AnimatedMachineItemRenderer)
        blockItemFromBlockModelMachine(ModBlocks.BOILER_FUSION);
        blockItemFromBlockModelMachine(ModBlocks.BREEDER_FUSION);
        blockItemFromBlockModelMachine(ModBlocks.CHIMNEY_BRICK);
        blockItemFromBlockModelMachine(ModBlocks.CHIMNEY_INDUSTRIAL);
        blockItemFromBlockModelMachine(ModBlocks.COKER);
        blockItemFromBlockModelMachine(ModBlocks.COLLECTOR);
        blockItemFromBlockModelMachine(ModBlocks.COMBINATION_OVEN);
        blockItemFromBlockModelMachine(ModBlocks.COMBUSTION_ENGINE);
        withExistingParent("compressor", modLoc("item/compressor_anim")); // Audit 7: animiertes Item (AnimatedMachineItemRenderer)
        blockItemFromBlockModelMachine(ModBlocks.COMPRESSOR_COMPACT);
        blockItemFromBlockModelMachine(ModBlocks.CONDENSER_POWERED);
        blockItemFromBlockModelMachine(ModBlocks.CONVEYOR_PRESS);
        blockItemFromBlockModelMachine(ModBlocks.COUPLER);
        withExistingParent("detector", modLoc("block/detector"));
        blockItemFromBlockModelMachine(ModBlocks.DIESELGEN);
        blockItemFromBlockModelMachine(ModBlocks.DIPOLE);
        blockItemFromBlockModelMachine(ModBlocks.DRONE);
        blockItemFromBlockModelMachine(ModBlocks.ELECTRIC_HEATER);
        blockItemFromBlockModelMachine(ModBlocks.ELECTROLYSER);
        blockItemFromBlockModelMachine(ModBlocks.EPRESS);
        blockItemFromBlockModelMachine(ModBlocks.EXPOSURE_CHAMBER);
        // machine_fensu: OBJ-модель лежит в block/machines/fensu (id блока — machine_fensu)
        blockItemFromBlockModelMachine(ModBlocks.FENSU, "fensu");
        // machine_battery_redd (FENSU2): OBJ-модель лежит в block/machines/fensu2_item
        blockItemFromBlockModelMachine(ModBlocks.FENSU2, "fensu2_item");
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_STORAGE_DRUM);
        blockItemFromBlockModelMachine(ModBlocks.FIREBOX);
        blockItemFromBlockModelMachine(ModBlocks.FURNACE_IRON);
        blockItemFromBlockModelMachine(ModBlocks.ELECTRIC_FURNACE);
        blockItemFromBlockModelMachine(ModBlocks.FURNACE_BRICK);
        blockItemFromBlockModelMachine(ModBlocks.FURNACE_STEEL);
        blockItemFromBlockModelMachine(ModBlocks.HEATEX);
        blockItemFromBlockModelMachine(ModBlocks.HEPHAESTUS);
        blockItemFromBlockModelMachine(ModBlocks.ICF);
        blockItemFromBlockModelMachine(ModBlocks.INDUSTRIAL_GENERATOR, "igen");
        blockItemFromBlockModelMachine(ModBlocks.INTAKE);
        withExistingParent(ModBlocks.KLYSTRON.getId().getPath(), modLoc("item/klystron_anim")); // Анимированный (rotor) — как в 1.7.10: BEWLR под фреймом
        withExistingParent(ModBlocks.KLYSTRON_CREATIVE.getId().getPath(), modLoc("item/klystron_creative_anim")); // Анимированный
        withExistingParent(ModBlocks.MHDT.getId().getPath(), modLoc("item/mhdt_anim")); // Анимированный
        blockItemFromBlockModelMachine(ModBlocks.MICROWAVE);
        blockItemFromBlockModelMachine(ModBlocks.MINING_LASER, "mining_laser_item"); // vI: s. o.
        blockItemFromBlockModelMachine(ModBlocks.OILBURNER);
        blockItemFromBlockModelMachine(ModBlocks.ORBUS);
        blockItemFromBlockModelMachine(ModBlocks.ORE_SLOPPER);
        blockItemFromBlockModelMachine(ModBlocks.PA_SOURCE);
        blockItemFromBlockModelMachine(ModBlocks.PLASMA_FORGE);
        blockItemFromBlockModelMachine(ModBlocks.PYROOVEN);
        blockItemFromBlockModelMachine(ModBlocks.QUADRUPOLE);
        blockItemFromBlockModelMachine(ModBlocks.RADIOLYSIS);
        blockItemFromBlockModelMachine(ModBlocks.RFC);
        blockItemFromBlockModelMachine(ModBlocks.ROTARY_FURNACE);
        blockItemFromBlockModelMachine(ModBlocks.FAN);
        withExistingParent("soyuz_capsule", modLoc("block/machines/soyuz_capsule_item"));
        withExistingParent("piston_inserter", modLoc("block/machines/piston_inserter_item"));
        withExistingParent("refueler", modLoc("block/machines/refueler"));
        withExistingParent("lantern_behemoth", "minecraft:block/cube_all").texture("all", modLoc("block/block_rust"));
        // Original ItemModMinecart: Basis-Symbol + Art-Overlay
        withExistingParent("cart_empty_wood", "item/generated").texture("layer0", modLoc("item/cart_base_wood")).texture("layer1", modLoc("item/cart_overlay_empty"));
        withExistingParent("cart_empty_steel", "item/generated").texture("layer0", modLoc("item/cart_base_steel")).texture("layer1", modLoc("item/cart_overlay_empty"));
        withExistingParent("cart_empty_painted", "item/generated").texture("layer0", modLoc("item/cart_base_painted")).texture("layer1", modLoc("item/cart_overlay_empty"));
        withExistingParent("cart_crate", "item/generated").texture("layer0", modLoc("item/cart_base_vanilla")).texture("layer1", modLoc("item/cart_overlay_crate"));
        withExistingParent("cart_destroyer_steel", "item/generated").texture("layer0", modLoc("item/cart_base_steel")).texture("layer1", modLoc("item/cart_overlay_destroyer"));
        withExistingParent("cart_destroyer_painted", "item/generated").texture("layer0", modLoc("item/cart_base_painted")).texture("layer1", modLoc("item/cart_overlay_destroyer"));
        withExistingParent("cart_powder_wood", "item/generated").texture("layer0", modLoc("item/cart_base_wood")).texture("layer1", modLoc("item/cart_overlay_powder"));
        withExistingParent("cart_powder_steel", "item/generated").texture("layer0", modLoc("item/cart_base_steel")).texture("layer1", modLoc("item/cart_overlay_powder"));
        withExistingParent("cart_powder_painted", "item/generated").texture("layer0", modLoc("item/cart_base_painted")).texture("layer1", modLoc("item/cart_overlay_powder"));
        withExistingParent("cart_semtex_wood", "item/generated").texture("layer0", modLoc("item/cart_base_wood")).texture("layer1", modLoc("item/cart_overlay_semtex"));
        withExistingParent("cart_semtex_steel", "item/generated").texture("layer0", modLoc("item/cart_base_steel")).texture("layer1", modLoc("item/cart_overlay_semtex"));
        withExistingParent("cart_semtex_painted", "item/generated").texture("layer0", modLoc("item/cart_base_painted")).texture("layer1", modLoc("item/cart_overlay_semtex"));
        withExistingParent("bobmazon_hidden", "item/generated").texture("layer0", modLoc("item/bobmazon_special"));
        withExistingParent("kit_custom", "item/generated").texture("layer0", modLoc("item/kit")).texture("layer1", modLoc("item/kit_1")).texture("layer2", modLoc("item/kit_2"));
        // prototype_kit: Original 1.7.10 ItemStarterKit -> setTextureName("hbm:prototype_kit") (flaches Sprite, ModItems.java:3794)
        withExistingParent("prototype_kit", "item/generated").texture("layer0", modLoc("item/prototype_kit"));
        withExistingParent("sawmill", modLoc("item/sawmill_anim")); // Audit 7: animiertes Item (AnimatedMachineItemRenderer)
        blockItemFromBlockModelMachine(ModBlocks.SOLIDIFIER);
        blockItemFromBlockModelMachine(ModBlocks.ASHPIT);
        blockItemFromBlockModelMachine(ModBlocks.REACTOR_RESEARCH);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_RADGEN);
        // краны: родитель — inventory-модель из craneBlock1to1 (blockstate-модели crane_*_north больше не генерируются)
        itemModelFromBlockResourcePath(ModBlocks.CRANE_INSERTER.getId().getPath(), "block/crane_inserter_inventory");
        itemModelFromBlockResourcePath(ModBlocks.CRANE_EXTRACTOR.getId().getPath(), "block/crane_extractor_inventory");
        itemModelFromBlockResourcePath(ModBlocks.CRANE_GRABBER.getId().getPath(), "block/crane_grabber_inventory");
        itemModelFromBlockResourcePath(ModBlocks.CRANE_BOXER.getId().getPath(), "block/crane_boxer_inventory");
        itemModelFromBlockResourcePath(ModBlocks.CRANE_UNBOXER.getId().getPath(), "block/crane_unboxer_inventory");
        blockItemFromBlockModelMachine(ModBlocks.SOURCE);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_BIGASSTANK);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_LARGE_TURBINE);
        blockItemFromBlockModelMachine(ModBlocks.LPW2);
        withExistingParent(ModBlocks.STEAM_ENGINE.getId().getPath(), modLoc("item/steam_engine_anim")); // Анимированный (поршень)
        withExistingParent("stirling", modLoc("item/stirling_anim"));
        withExistingParent("stirling_creative", modLoc("item/stirling_creative_anim"));
        withExistingParent("stirling_steel", modLoc("item/stirling_steel_anim"));
        blockItemFromBlockModelMachine(ModBlocks.STRAND_CASTER);
        withExistingParent(ModBlocks.THRESHER.getId().getPath(), modLoc("item/thresher_anim")); // Анимированный (ротор)
        withExistingParent(ModBlocks.TORUS.getId().getPath(), modLoc("item/torus_anim")); // Анимированный
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_SATLINK, "machine_satlink_item"); // vI: s. o.
        blockItemFromBlockModelMachine(ModBlocks.SAT_DOCK);
        blockItemFromBlockModelMachine(ModBlocks.TURBINEGAS);
        blockItemFromBlockModelMachine(ModBlocks.WATZ_PUMP);
        blockItemFromBlockModelMachine(ModBlocks.CHUNGUS);


        blockItemFromBlockModel(ModBlocks.FLUID_VALVE);
        blockItemFromBlockModelMachine(ModBlocks.FLUID_PUMP);
        blockItemFromBlockModel(ModBlocks.FLUID_EXHAUST);
        // Cargo elevator: 3D-модель (Nucleus machine_parts_loader), не спрайт —
        // старая item/generated + layer0=elevator.png рисовала весь спрайт-лист.
        blockItemFromBlockModel(ModBlocks.CARGO_ELEVATOR);

        // Ранее: assets/.../models/item/*.json с parent = блок или простая generated/handheld-текстура
        blockItemFromBlockModelBomb(ModBlocks.AIRBOMB);
        itemModelFromBlockResourcePath("airbomb_a", "block/bomb/airbomb");
        itemModelFromBlockResourcePath("airnukebomb_a", "block/bomb/balebomb_test");
        blockItemFromBlockModelBomb(ModBlocks.BALEBOMB_TEST);
        blockItemFromBlockModel(ModBlocks.NUCLEAR_FALLOUT);
        blockItemFromBlockModel(ModBlocks.BLOCK_FALLOUT);

        blockItemFromBlockModel(ModBlocks.ASBESTOS_ORE);
        blockItemFromBlockModel(ModBlocks.B29);
        blockItemFromBlockModel(ModBlocks.SOYUZ_LAUNCHER);
        blockItemFromBlockModelMachine(ModBlocks.LAUNCHPAD_SOYUZ);
        blockItemFromBlockModelMachine(ModBlocks.MACHINE_FORCEFIELD, "machine_forcefield_item");
        blockItemFromBlockModelMachine(ModBlocks.COMPACT_LAUNCHER);
        blockItemFromBlockModelMachine(ModBlocks.LAUNCH_TABLE);
        blockItemFromBlockModel(ModBlocks.DECO_SOYUZ_ROCKET);
        // Original ItemCustomMissilePart: Symbol je Teiltyp (mp_thruster/mp_fuselage/...), Chips eigene
        // vJ: Teile mit MissilePart-Eintrag zeichnet das Original per ItemRenderMissilePart als OBJ -> builtin/entity
        com.hbm_m.item.missile.MissilePartItems.ICONS.forEach((id, icon) -> {
            if (com.hbm_m.item.missile.MissilePartItems.RENDER.containsKey(id)) builtinEntityItem(id);
            else withExistingParent(id, "item/generated").texture("layer0", modLoc("item/" + icon));
        });
        getBuilder("missile_custom").parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"));
        // Baukastengranate (ItemRenderGrenade per BEWLR) und ihre Teile
        // ItemCrucible (ItemRenderCrucible per BEWLR)
        getBuilder("crucible_sword").parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"));
        // ItemBoltgun (ItemRenderBoltgun per BEWLR)
        getBuilder("boltgun").parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"));
        getBuilder("grenade_universal").parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity")); // wie die SEDNA-Waffen: Transformationen macht GunItemRenderer
        for (var m : new java.util.Map[] { com.hbm_m.item.weapon.grenade.GrenadeItems.GRENADE_SHELL, com.hbm_m.item.weapon.grenade.GrenadeItems.GRENADE_FILLING,
                com.hbm_m.item.weapon.grenade.GrenadeItems.GRENADE_FUZE, com.hbm_m.item.weapon.grenade.GrenadeItems.GRENADE_EXTRA }) {
            for (Object sup : m.values()) simpleItem((dev.architectury.registry.registries.RegistrySupplier<net.minecraft.world.item.Item>) sup);
        }
        generateSednaWeaponItemModels();
        // Restport: B92 (BEWLR GunB92ItemRenderer; Inventar zeigt das flache Icon gun_b92_icon), Zellen, Achievement-Icons
        getBuilder("gun_b92").parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity")).guiLight(net.minecraft.client.renderer.block.model.BlockModel.GuiLight.FRONT);
        simpleItemModelByName("gun_b92_icon", "gun_b92");
        simpleItem(ModItems.GUN_B92_AMMO);
        simpleItem(ModItems.NUGGET_TITANIUM);
        simpleItem(ModItems.NUGGET_COPPER);
        simpleItem(ModItems.NUGGET_TUNGSTEN);
        simpleItem(ModItems.NUGGET_ALUMINIUM);
        simpleItem(ModItems.NUGGET_BORON);
        simpleItem(ModItems.NUGGET_LITHIUM);
        simpleItem(ModItems.NUGGET_SODIUM);
        simpleItem(ModItems.NUGGET_STRONTIUM);
        simpleItem(ModItems.DEMOSHAPE_IRON);
        simpleItem(ModItems.DEMOSHAPE_STEEL);
        simpleItem(ModItems.DEMOSHAPE_CUSTOM);
        simpleItem(ModItems.MOLD_DEMOSHAPE);
        simpleItem(ModItems.WEAPONIZED_STARBLASTER_CELL);
        for (RegistrySupplier<Item> ach : java.util.List.of(ModItems.ACHIEVEMENT_ICON_GOFISH, ModItems.ACHIEVEMENT_ICON_ACID, ModItems.ACHIEVEMENT_ICON_BALLS,
                ModItems.ACHIEVEMENT_ICON_DIGAMMASEE, ModItems.ACHIEVEMENT_ICON_DIGAMMAFEEL, ModItems.ACHIEVEMENT_ICON_DIGAMMAKNOW,
                ModItems.ACHIEVEMENT_ICON_DIGAMMAKAUAIMOHO, ModItems.ACHIEVEMENT_ICON_DIGAMMAUPONTOP, ModItems.ACHIEVEMENT_ICON_DIGAMMAFOROURRIGHT,
                ModItems.ACHIEVEMENT_ICON_QUESTIONMARK)) simpleItem(ach);
        withExistingParent("custom_machine", modLoc("block/custom_machine"));
        withExistingParent("missile_soyuz", "item/generated").texture("layer0", modLoc("item/missile_soyuz_0"));
        withExistingParent("missile_soyuz_luna", "item/generated").texture("layer0", modLoc("item/missile_soyuz_1"));
        withExistingParent("missile_soyuz_postwar", "item/generated").texture("layer0", modLoc("item/missile_soyuz_2"));
        // Колючая проволока: item-модели ссылаются на ручные составные OBJ-модели блоков
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE);
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE_FIRE);
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE_POISON);
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE_RAD);
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE_WITHER);
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE_ACID);
        blockItemFromBlockModel(ModBlocks.BARBED_WIRE_ULTRADEATH);
        withExistingParent("reinforced_glass_pane", "item/generated").texture("layer0", modLoc("block/reinforced_glass_pane"));
        blockItemFromBlockModelReference(ModBlocks.BARREL_CORRODED);
        blockItemFromBlockModel(ModBlocks.BARREL_IRON);
        blockItemFromBlockModel(ModBlocks.BARREL_LOX);
        blockItemFromBlockModelReference(ModBlocks.BARREL_ANTIMATTER);
        blockItemFromBlockModel(ModBlocks.BARREL_PINK);
        blockItemFromBlockModelReference(ModBlocks.BARREL_PLASTIC);
        blockItemFromBlockModel(ModBlocks.BARREL_RED);
        blockItemFromBlockModelReference(ModBlocks.BARREL_STEEL);
        blockItemFromBlockModel(ModBlocks.BARREL_TAINT);
        blockItemFromBlockModelReference(ModBlocks.BARREL_TCALLOY);
        // vitrified_barrel: machine-verified reference-позы (ISBRH, gui yaw -45 =
        // 1.7.10: glRotatef(45)+glRotatef(-90) GUI-обёртки без ItemRenderBase-инверсии), иначе локальный display.
        blockItemFromBlockModelReference(ModBlocks.BARREL_VITRIFIED);
        blockItemFromBlockModel(ModBlocks.BARREL_YELLOW);
        blockItemFromBlockModel(ModBlocks.C4);
        blockItemFromBlockModel(ModBlocks.CINNABAR_ORE);
        blockItemFromBlockModel(ModBlocks.COBALT_ORE);
        blockItemFromBlockModel(ModBlocks.CRATE_CONSERVE);
        blockItemFromBlockModel(ModBlocks.DET_MINER);
        blockItemFromBlockModel(ModBlocks.DORNIER);
        blockItemFromBlockModel(ModBlocks.EXPLOSIVE_CHARGE);
        blockItemFromBlockModel(ModBlocks.FLUORITE_ORE);
        blockItemFromBlockModel(ModBlocks.FREAKY_ALIEN_BLOCK);
        blockItemFromBlockModel(ModBlocks.GEIGER_COUNTER_BLOCK);
        blockItemFromBlockModel(ModBlocks.LAMP_DEMON);
        blockItemFromBlockModel(ModBlocks.LEAD_ORE);
        blockItemFromBlockModel(ModBlocks.LEAD_ORE_DEEPSLATE);
        blockItemFromBlockModel(ModBlocks.LIGNITE_ORE);
        blockItemFromBlockModelBomb(ModBlocks.MINE_AP);
        blockItemFromBlockModelBomb(ModBlocks.MINE_FAT);
        blockItemFromBlockModelBomb(ModBlocks.MINE_HE);
        blockItemFromBlockModelBomb(ModBlocks.MINE_NAVAL);
        blockItemFromBlockModelBomb(ModBlocks.MINE_SHRAP);
        blockItemFromBlockModel(ModBlocks.NUCLEAR_CHARGE);
        blockItemFromBlockModel(ModBlocks.RAREGROUND_ORE);
        blockItemFromBlockModel(ModBlocks.RAREGROUND_ORE_DEEPSLATE);
        blockItemFromBlockModel(ModBlocks.REBAR);
        blockItemFromBlockModel(ModBlocks.REFINERY);
        blockItemFromBlockModel(ModBlocks.SHREDDER);
        blockItemFromBlockModel(ModBlocks.SMOKE_BOMB);
        blockItemFromBlockModel(ModBlocks.SULFUR_ORE);
        withGeneratedBlockParent("switch", "block/switch_on");
        // tape_recorder: блок-модель лежит в block/deco/tape_recorder (blockstate использует её же)
        itemModelFromBlockResourcePath(ModBlocks.TAPE_RECORDER.getId().getPath(), "block/deco/tape_recorder");
        blockItemFromBlockModel(ModBlocks.THORIUM_ORE);
        blockItemFromBlockModel(ModBlocks.THORIUM_ORE_DEEPSLATE);
        blockItemFromBlockModel(ModBlocks.TITANIUM_ORE);
        blockItemFromBlockModel(ModBlocks.TITANIUM_ORE_DEEPSLATE);
        blockItemFromBlockModel(ModBlocks.TUNGSTEN_ORE);
        blockItemFromBlockModel(ModBlocks.WASTE_CHARGE);

        withExistingParent(ModItems.BOT_PRIME_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.UFO_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.RAD_BEAST_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.MASKMAN_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.HUNTER_CHOPPER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.DUCK_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.FBI_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.FBI_DRONE_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.QUACKOS_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.PIGEON_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.UNDEAD_SOLDIER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.PLASTIC_BAG_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.TEST_DUMMY_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.CYBER_CRAB_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.TESLA_CRAB_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.TAINT_CRAB_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_BRAWLER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_BEHEMOTH_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_BRENDA_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_BOMBARDIER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_BLASTER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_SCOUT_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_NUCLEAR_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.GLYPHID_DIGGER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.PARASITE_MAGGOT_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.NOLO_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.ENTITY_MOB_TAINTED_CREEPER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.ENTITY_MOB_VOLATILE_CREEPER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.ENTITY_MOB_PHOSGENE_CREEPER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.ENTITY_MOB_GOLD_CREEPER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));
        withExistingParent(ModItems.ENTITY_MOB_NUCLEAR_CREEPER_SPAWN_EGG.getId().getPath(), mcLoc("item/template_spawn_egg"));

        simpleItem(ModItems.GRENADE);
        simpleItem(ModItems.GRENADESLIME);
        simpleItem(ModItems.GRENADESMART);
        simpleItem(ModItems.SULFUR);
        simpleItem(ModItems.COKE_PETROLEUM);
        simpleItem(ModItems.ASH_WOOD);
        // Original ItemPlasticScrap: alle Metas mit derselben Textur scrap_plastic
        for (var scrap : ModItems.SCRAP_PLASTIC_VARIANTS.values()) {
            withExistingParent(scrap.getId().getPath(), "item/generated").texture("layer0", modLoc("item/scrap_plastic"));
        }
        // Original ItemUnstable Meta 1-3: hs-elements / hs-arsenic / hs-vault
        simpleItem(ModItems.INGOT_U238M2_1);
        simpleItem(ModItems.INGOT_U238M2_2);
        simpleItem(ModItems.INGOT_U238M2_3);
        simpleItem(ModItems.ASH_COAL);
        simpleItem(ModItems.ASH_MISC);
        simpleItem(ModItems.ASH_FLY);
        simpleItem(ModItems.ASH_SOOT);
        simpleItem(ModItems.OIL_TAR_CRUDE);
        simpleItem(ModItems.OIL_TAR_CRACK);
        simpleItem(ModItems.OIL_TAR_COAL);
        simpleItem(ModItems.OIL_TAR_WOOD);
        simpleItem(ModItems.OIL_TAR_WAX);
        simpleItem(ModItems.OIL_TAR_PARAFFIN);
        simpleItem(ModItems.FLUORITE);
        simpleItem(ModItems.LIGNITE);
        simpleItem(ModItems.COAL_ETERNAL);
        // cinnabar: текстура item/cinnabar.png из 1.7.10 не портирована — пока используем ближайшую
        // существующую киноварь-текстуру (item/bedrock_ore_fragment_cinnabar.png) как замену,
        // чтобы предмет не оставался с missing-моделью.
        withExistingParent(ModItems.CINNABAR.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/bedrock_ore_fragment_cinnabar"));
        simpleItem(ModItems.FIREBRICK);
        simpleItem(ModItems.FIRECLAY_BALL);
        simpleItem(ModItems.ARMOR_BATTERY);
        simpleItem(ModItems.ARMOR_BATTERY_MK2);
        simpleItem(ModItems.ARMOR_BATTERY_MK3);
        simpleItem(ModItems.RAREGROUND_ORE_CHUNK);
        simpleItem(ModItems.URANIUM_RAW);
        simpleItem(ModItems.LEAD_RAW);
        simpleItem(ModItems.THORIUM_RAW);
        simpleItem(ModItems.TITANIUM_RAW);
        simpleItem(ModItems.TUNGSTEN_RAW);
        simpleItemModelByName("bucket_crude_oil", "bucket_crude_oil");
        simpleItemModelByName("iron_plate", "iron_plate");
        simpleItemModelByName("titanium_stamp_plate", "titanium_stamp_plate");
        withExistingParent(ModItems.BLUEPRINT_FOLDER.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/blueprint_folder"));
        simpleItem(ModItems.BLUEPRINT_FOLDER_DISCOVER);
        simpleItem(ModItems.BLUEPRINT_FOLDER_SECRET);
        // ItemBlueprints.getIcon: blau / discover / secret / 528 (Eigenschaft hbm_m:blueprint)
        {
            var bp = withExistingParent("blueprints", "item/generated").texture("layer0", modLoc("item/blueprints"));
            String[] v = { "discover", "secret", "528" };
            for (int i = 0; i < v.length; i++) {
                withExistingParent("blueprints_" + v[i], "item/generated").texture("layer0", modLoc("item/blueprints_" + v[i]));
                bp.override().predicate(modLoc("blueprint"), i + 1 - 0.01F).model(new net.minecraftforge.client.model.generators.ModelFile.UncheckedModelFile(modLoc("item/blueprints_" + v[i]))).end();
            }
        }
        blockItemFromBlockModel(ModBlocks.STRAWBERRY_BUSH);

        java.util.List.of(
                ModMaterialItems.get(ModMaterials.ALUMINIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.BERYLLIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.CHARRED, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.CINNEBAR, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.COAL, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.COBALT, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.COPPER, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.DIAMOND, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.FLUORITE, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.GOLD, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.HARDENED, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.HORN, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.IRON, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.LAPIS, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.LEAD, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.LITHIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.NITER, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.OSMIRIDIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.PHOSPHORUS, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.PLUTONIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.PULSAR, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.RARE, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.REDSTONE, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.SCHRABIDIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.SCHRARANIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.STARMETAL, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.SULFUR, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.THORIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.TITANIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.TRIXITE, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.TUNGSTEN, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.URANIUM, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.VIRUS, MaterialShape.CRYSTAL),
                ModMaterialItems.get(ModMaterials.XEN, MaterialShape.CRYSTAL)
        ).forEach(this::crystalItem);

        java.util.List.of(
                ModItems.DRILL_TITANIUM,
                // setFull3D() im Original
                ModItems.SYRINGE_EMPTY,
                ModItems.SYRINGE_METAL_EMPTY,
                ModItems.SYRINGE_METAL_STIMPAK,
                ModItems.SYRINGE_METAL_MEDX,
                ModItems.SYRINGE_METAL_PSYCHO,
                ModItems.SYRINGE_METAL_SUPER,
                ModItems.SYRINGE_TAINT,
                ModItems.SYRINGE_MKUNICORN,
                ModItems.SYRINGE_ANTIDOTE,
                ModItems.SYRINGE_POISON,
                ModItems.SYRINGE_AWESOME,
                ModItems.CIGARETTE,
                ModItems.CRACKPIPE,
                ModItems.CRUCIBLE_TEMPLATE
        ).forEach(this::handheldItem);

        // DEV: importierte fehlende Items aus dem Original-HBM (zur Sichtung)
        java.util.List.of(
                ModItems.ALLOY_LEGS,
                ModItems.ALLOY_PLATE,
                ModItems.AMMO_ARTY,
                ModItems.AMMO_ARTY_CARGO,
                ModItems.AMMO_ARTY_CHLORINE,
                ModItems.AMMO_ARTY_CLASSIC,
                ModItems.AMMO_ARTY_HE,
                ModItems.AMMO_ARTY_MINI_NUKE,
                ModItems.AMMO_ARTY_MINI_NUKE_MULTI,
                ModItems.AMMO_ARTY_MUSTARD_GAS,
                ModItems.AMMO_ARTY_NUKE,
                ModItems.AMMO_ARTY_PHOSGENE,
                ModItems.AMMO_ARTY_PHOSPHORUS,
                ModItems.AMMO_ARTY_PHOSPHORUS_MULTI,
                ModItems.AMMO_BAG,
                ModItems.AMMO_BAG_INFINITE,
                ModItems.AMMO_CONTAINER,
                ModItems.AMMO_DGK,
                ModItems.AMMO_FIREEXT,
                ModItems.AMMO_FIREEXT_FOAM,
                ModItems.AMMO_FIREEXT_SAND,
                ModItems.AMMO_SHELL,
                ModItems.AMMO_SHELL_APFSDS_DU,
                ModItems.AMMO_SHELL_APFSDS_T,
                ModItems.AMMO_SHELL_EXPLOSIVE,
                ModItems.AMMO_SHELL_W9,
                ModItems.AMS_CATALYST_ALUMINIUM,
                ModItems.AMS_CATALYST_BERYLLIUM,
                ModItems.AMS_CATALYST_BLANK,
                ModItems.AMS_CATALYST_CAESIUM,
                ModItems.AMS_CATALYST_CERIUM,
                ModItems.AMS_CATALYST_COBALT,
                ModItems.AMS_CATALYST_COPPER,
                ModItems.AMS_CATALYST_DINEUTRONIUM,
                ModItems.AMS_CATALYST_EUPHEMIUM,
                ModItems.AMS_CATALYST_IRON,
                ModItems.AMS_CATALYST_LITHIUM,
                ModItems.AMS_CATALYST_NIOBIUM,
                ModItems.AMS_CATALYST_SCHRABIDIUM,
                ModItems.AMS_CATALYST_STRONTIUM,
                ModItems.AMS_CATALYST_THORIUM,
                ModItems.AMS_CATALYST_TUNGSTEN,
                ModItems.AMS_CORE_EYEOFHARMONY,
                ModItems.AMS_CORE_SING,
                ModItems.AMS_CORE_THINGY,
                ModItems.AMS_CORE_WORMHOLE,
                ModItems.AMS_LENS,
                ModItems.ANALYSIS_TOOL,
                ModItems.ANALYZER,
                ModItems.ANCHOR_REMOTE,
                ModItems.APPLE_EUPHEMIUM,
                ModItems.APPLE_LEAD,
                ModItems.APPLE_SCHRABIDIUM,
                ModItems.ARC_ELECTRODE,
                ModItems.CRYSTAL_HORN,
                ModItems.CRYSTAL_CHARRED,
                ModItems.ARC_ELECTRODE_LANTHANIUM,
                ModItems.ARC_ELECTRODE_DESH,
                ModItems.ARC_ELECTRODE_SATURNITE,
                ModItems.ARC_ELECTRODE_BURNT_GRAPHITE,
                ModItems.ARC_ELECTRODE_BURNT_LANTHANIUM,
                ModItems.ARC_ELECTRODE_BURNT_DESH,
                ModItems.ARC_ELECTRODE_BURNT_SATURNITE,
                ModItems.ARMOR_POLISH,
                ModItems.ASBESTOS_LEGS,
                ModItems.ASBESTOS_PLATE,
                ModItems.ASHGLASSES,
                ModItems.ASSEMBLY_NUKE,
                ModItems.ATTACHMENT_MASK,
                ModItems.ATTACHMENT_MASK_MONO,
                ModItems.AUSTRALIUM_III,
                ModItems.BACK_TESLA,
                ModItems.BALEFIRE_AND_HAM,
                ModItems.BALEFIRE_SCRAMBLED,
                ModItems.BALL_DYNAMITE,
                ModItems.BALL_FIRECLAY,
                ModItems.BALL_RESIN,
                ModItems.BALL_TATB,
                ModItems.BALLISTIC_GAUNTLET,
                ModItems.BALLISTITE,
                ModItems.BANDAID,
                ModItems.BATHWATER,
                ModItems.BATHWATER_MK2,
                ModItems.BDCL,
                ModItems.BEDROCK_ORE_FRAGMENT,
                ModItems.BETA,
                ModItems.BIG_SWORD,
                ModMaterialItems.get(ModMaterials.ACTINIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AM241, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AM242, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AM_MIX, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AMERICIUM_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AU198, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AUSTRALIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AUSTRALIUM_GREATER, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.AUSTRALIUM_LESSER, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.BALEFIRE_GOLD, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.BERYLLIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.BISMUTH, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.CO60, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.COBALT, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.FLASHLEAD, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.GH336, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.HES, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.LES_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.MOX_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.NEPTUNIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.NEPTUNIUM_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.NUCLEAR_WASTE, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PB209, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PO210BE, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.POLONIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM238, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PU238BE, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM239, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM240, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM241, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.PU_MIX, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.RA226, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.RA226BE, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.SCHRABIDIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.SCHRABIDIUM_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.SOLINIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.SR90, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.TECHNETIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.THORIUM232, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.THORIUM_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.URANIUM233, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.URANIUM235, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.URANIUM238, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.URANIUM, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.URANIUM_FUEL, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.UZH, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.YHARONITE, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.ZFB_AM_MIX, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.ZFB_BISMUTH, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.ZFB_PU241, MaterialShape.BILLET),
                ModMaterialItems.get(ModMaterials.ZIRCONIUM, MaterialShape.BILLET),
                ModItems.BIO_WAFER,
                ModItems.BIOMASS,
                ModItems.BIOMASS_COMPRESSED,
                ModItems.BLADE_METEORITE,
                ModItems.BLADE_TUNGSTEN,
                ModItems.BLADES_ADVANCED_ALLOY,
                ModItems.BLADES_DESH,
                ModItems.BLADES_STEEL,
                ModItems.BLADES_TITANIUM,
                ModItems.BOARD_COPPER,
                ModItems.SATELLITE_SPY,
                ModItems.SATELLITE_SCANNER,
                ModItems.SATELLITE_RADAR,
                ModItems.SATELLITE_MINER_ASTRO,
                ModItems.SATELLITE_MINER_LUNAR,
                ModItems.SATELLITE_PRECISION_LASER,
                ModItems.SATELLITE_DEATH_RAY,
                ModItems.SATELLITE_XENIUM_RESONATOR,
                ModItems.SATELLITE_RELAY,
                ModItems.SATELLITE_DETECTOR,
                ModItems.SATELLITE_RAY_SCAN,
                ModItems.SATELLITE_SCIENCE,
                ModItems.SATELLITE_SCIENCE_ASSEMBLER,
                ModItems.SATELLITE_SCIENCE_SENSOR,
                ModItems.ORBITAL_ASSEMBLY_CRYSTAL_CIRCUIT,
                ModItems.CIRCUIT_CRYSTAL,
                ModItems.COAL_ETERNAL,
                ModItems.FUEL_ADDITIVE_ANTIKNOCK,
                ModItems.FUEL_ADDITIVE_DEICER,
                ModItems.PAGE_OF_PAGE1,
                ModItems.PAGE_OF_PAGE2,
                ModItems.PAGE_OF_PAGE3,
                ModItems.PAGE_OF_PAGE4,
                ModItems.PAGE_OF_PAGE5,
                ModItems.PAGE_OF_PAGE6,
                ModItems.PAGE_OF_PAGE7,
                ModItems.PAGE_OF_PAGE8,
                ModItems.INGOT_METAL_SCRAP,
                ModItems.INGOT_METAL_INGOT,
                ModItems.INGOT_METAL_COUNTER,
                ModItems.INGOT_METAL_KEY,
                ModItems.INGOT_METAL_BEACON,
                ModItems.INGOT_METAL_CASING,
                ModItems.INGOT_METAL_CLOCKWORK,
                ModItems.INGOT_METAL_BAR,
                ModItems.INGOT_METAL_DETECTOR,
                ModItems.STAMP_BOOK_PRINTING1,
                ModItems.STAMP_BOOK_PRINTING2,
                ModItems.STAMP_BOOK_PRINTING3,
                ModItems.STAMP_BOOK_PRINTING4,
                ModItems.STAMP_BOOK_PRINTING5,
                ModItems.STAMP_BOOK_PRINTING6,
                ModItems.STAMP_BOOK_PRINTING7,
                ModItems.STAMP_BOOK_PRINTING8,
                ModItems.CIRCUIT_STAR_PIECE_BOARD_BLANK,
                ModItems.CIRCUIT_STAR_PIECE_BOARD_TRANSISTOR,
                ModItems.CIRCUIT_STAR_PIECE_BOARD_CONVERTER,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_NORTH,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_SOUTH,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_IO,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_BUS,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_CHIPSET,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_CMOS,
                ModItems.CIRCUIT_STAR_PIECE_BRIDGE_BIOS,
                ModItems.CIRCUIT_STAR_PIECE_CPU_REGISTER,
                ModItems.CIRCUIT_STAR_PIECE_CPU_CLOCK,
                ModItems.CIRCUIT_STAR_PIECE_CPU_LOGIC,
                ModItems.CIRCUIT_STAR_PIECE_CPU_CACHE,
                ModItems.CIRCUIT_STAR_PIECE_CPU_EXT,
                ModItems.CIRCUIT_STAR_PIECE_CPU_SOCKET,
                ModItems.CIRCUIT_STAR_PIECE_MEM_SOCKET,
                ModItems.CIRCUIT_STAR_PIECE_MEM_16K_A,
                ModItems.CIRCUIT_STAR_PIECE_MEM_16K_B,
                ModItems.CIRCUIT_STAR_PIECE_MEM_16K_C,
                ModItems.CIRCUIT_STAR_PIECE_MEM_16K_D,
                ModItems.CIRCUIT_STAR_PIECE_CARD_BOARD,
                ModItems.CIRCUIT_STAR_PIECE_CARD_PROCESSOR,
                ModItems.CIRCUIT_STAR_COMPONENT_CHIPSET,
                ModItems.CIRCUIT_STAR_COMPONENT_CPU,
                ModItems.CIRCUIT_STAR_COMPONENT_RAM,
                ModItems.CIRCUIT_STAR_COMPONENT_CARD,
                ModItems.BATTERY_SC_EMPTY,
                ModItems.BATTERY_SC_WASTE,
                ModItems.BATTERY_SC_RA226,
                ModItems.BATTERY_SC_TC99,
                ModItems.BATTERY_SC_CO60,
                ModItems.BATTERY_SC_PU238,
                ModItems.BATTERY_SC_PO210,
                ModItems.BATTERY_SC_AU198,
                ModItems.BATTERY_SC_PB209,
                ModItems.BATTERY_SC_AM241,
                ModItems.BATTERY_POTATOS,
                ModItems.MEMORY,
                ModItems.KEY_KIT,
                ModItems.KEY_FAKE,
                ModItems.RECORD_LC,
                ModItems.RECORD_SS,
                ModItems.RECORD_VC,
                ModItems.RECORD_GLASS,
                ModItems.BOAT_RUBBER,
                ModItems.BOBMAZON,
                ModItems.BOLT_SPIKE,
                ModItems.BOMB_CALLER,
                ModItems.BOMB_WAFFLE,
                ModItems.BOOK_GUIDE,
                ModItems.BOOK_LEMEGETON,
                ModItems.BOOK_OF_,
                ModItems.BOOK_SECRET,
                ModItems.BOTTLE2_EMPTY,
                ModItems.BOTTLE2_FRITZ,
                ModItems.BOTTLE2_KORL,
                ModItems.BOTTLE2_SUNSET,
                ModItems.BOTTLE_CHERRY,
                ModItems.BOTTLE_EMPTY,
                ModItems.BOTTLE_MERCURY,
                ModItems.BOTTLE_NUKA,
                ModItems.BOTTLE_QUANTUM,
                ModItems.BOTTLE_RAD,
                ModItems.BOTTLE_SPARKLE,
                ModItems.BOTTLED_CLOUD,
                ModItems.BOY_BULLET,
                ModItems.BOY_IGNITER,
                ModItems.BOY_KIT,
                ModItems.BOY_PROPELLANT,
                ModItems.BOY_SHIELDING,
                ModItems.BOY_TARGET,
                ModItems.BROKEN_ITEM,
                ModItems.EXPLOSIVE_LENSES,
                ModItems.BUCKET_ACID,
                ModItems.BUCKET_MUD,
                ModItems.BUCKET_SCHRABIDIC_ACID,
                ModItems.BUCKET_SULFURIC_ACID,
                ModItems.BUCKET_TOXIC,
                ModItems.BURNT_BARK,
                ModItems.CANISTER_EMPTY,
                ModItems.CANISTER_NAPALM,
                ModItems.CANNED_SLIME,
                ModItems.CANTEEN_VODKA,
                ModItems.CAP_FRITZ,
                ModItems.CAP_KORL,
                ModItems.CAP_NUKA,
                ModItems.CAP_QUANTUM,
                ModItems.CAP_RAD,
                ModItems.CAP_SPARKLE,
                ModItems.CAP_STAR,
                ModItems.CAP_SUNSET,
                ModItems.CAPE_GASMASK,
                ModItems.CAPE_HIDDEN,
                ModItems.CAPE_RADIATION,
                ModItems.CAPE_SCHRABIDIUM,
                ModItems.CARD_AOS,
                ModItems.CARD_QOS,
                ModItems.CASING_BAG,
                ModItems.CATALYST_CLAY,
                ModItems.CATALYTIC_CONVERTER,
                ModItems.CBT_DEVICE,
                ModItems.CELL_ANTI_SCHRABIDIUM,
                ModItems.CELL_ANTIMATTER,
                ModItems.CELL_BALEFIRE,
                ModItems.CELL_DEUTERIUM,
                ModItems.CELL_EMPTY,
                ModItems.CELL_PUF6,
                ModItems.CELL_TRITIUM,
                ModItems.CELL_UF6,
                ModItems.CHEESE,
                ModItems.CHEMISTRY_SET,
                ModItems.CHEMISTRY_SET_BORON,
                ModItems.CHLORINE_PINWHEEL,
                ModItems.CHOCOLATE,
                ModItems.CHOCOLATE_MILK,
                ModItems.CHOPPER,
                ModItems.CHOPPER_BLADES,
                ModItems.CHOPPER_GUN,
                ModItems.CHOPPER_HEAD,
                ModItems.CHOPPER_TAIL,
                ModItems.CHOPPER_TORSO,
                ModItems.CHOPPER_WING,
                ModItems.CINNEBAR,
                ModItems.CIRCUIT_STAR,
                ModItems.CLAY_TABLET,
                ModItems.CMB_BOOTS,
                ModItems.CMB_HELMET,
                ModItems.CMB_LEGS,
                ModItems.CMB_PLATE,
                ModItems.COAL_INFERNAL,
                ModItems.COBALT_LEGS,
                ModItems.COBALT_PLATE,
                ModItems.COFFEE,
                ModItems.COFFEE_RADIUM,
                ModItems.COIN_CREEPER,
                ModItems.COIN_MASKMAN,
                ModItems.COIN_RADIATION,
                ModItems.COIN_TOKEN,
                ModItems.COIN_UFO,
                ModItems.COIN_WORM,
                ModItems.COMPONENT_EMITTER,
                ModItems.COMPONENT_LIMITER,
                ModItems.CONTAINMENT_BOX,
                ModItems.CORDITE,
                ModItems.COTTON_CANDY,
                ModItems.CRATE_CALLER,
                ModItems.CUBE_POWER,
                ModItems.CUSTOM_AMAT,
                ModItems.CUSTOM_DIRTY,
                ModItems.CUSTOM_FALL,
                ModItems.CUSTOM_HYDRO,
                ModItems.CUSTOM_KIT,
                ModItems.CUSTOM_NUKE,
                ModItems.CUSTOM_SCHRAB,
                ModItems.CUSTOM_TNT,
                ModItems.DEBRIS_CONCRETE,
                ModItems.DEBRIS_ELEMENT,
                ModItems.DEBRIS_EXCHANGER,
                ModItems.DEBRIS_FUEL,
                ModItems.DEBRIS_GRAPHITE,
                ModItems.DEBRIS_METAL,
                ModItems.DEBRIS_SHRAPNEL,
                ModItems.DEFINITELYFOOD,
                ModItems.DEFUSER_GOLD,
                ModItems.DEMON_CORE_CLOSED,
                ModItems.DEMON_CORE_OPEN,
                ModItems.DETONATOR_DEADMAN,
                ModItems.DEUTERIUM_FILTER,
                ModItems.DNT_BOOTS,
                ModItems.DNT_HELMET,
                ModItems.DNT_LEGS,
                ModItems.DNT_PLATE,
                ModItems.DOOR_RED,
                ModItems.DRAX,
                ModItems.DRAX_MK2,
                ModItems.DRAX_MK3,
                ModItems.DRILLBIT_DESH,
                ModItems.DRILLBIT_DESH_DIAMOND,
                ModItems.DRILLBIT_FERRO,
                ModItems.DRILLBIT_FERRO_DIAMOND,
                ModItems.DRILLBIT_HSS,
                ModItems.DRILLBIT_HSS_DIAMOND,
                ModItems.DRILLBIT_STEEL,
                ModItems.DRILLBIT_STEEL_DIAMOND,
                ModItems.DRILLBIT_TCALLOY,
                ModItems.DRILLBIT_TCALLOY_DIAMOND,
                ModItems.DRONE_LINKER,
                ModItems.DRONE_PATROL,
                ModItems.DRONE_PATROL_CHUNKLOADING,
                ModItems.DRONE_PATROL_EXPRESS,
                ModItems.DRONE_PATROL_EXPRESS_CHUNKLOADING,
                ModItems.DRONE_REQUEST,
                ModItems.DWARVEN_PICKAXE,
                ModItems.DYSFUNCTIONAL_REACTOR,
                ModItems.EGG_BALEFIRE,
                ModItems.EGG_BALEFIRE_SHARD,
                ModItems.EGG_GLYPHID,
                ModItems.ENERGY_CORE,
                ModItems.ENTANGLEMENT_KIT,
                ModItems.EUPHEMIUM_BOOTS,
                ModItems.EUPHEMIUM_HELMET,
                ModItems.EUPHEMIUM_LEGS,
                ModItems.EUPHEMIUM_PLATE,
                ModItems.FALLOUT,
                ModItems.FILTER_COAL,
                ModItems.FINS_BIG_STEEL,
                ModItems.FINS_FLAT,
                ModItems.FINS_QUAD_TITANIUM,
                ModItems.FINS_SMALL_STEEL,
                ModItems.FINS_TRI_STEEL,
                ModItems.FLAME_CONSPIRACY,
                ModItems.FLAME_OPINION,
                ModItems.FLAME_POLITICS,
                ModItems.FLAME_PONY,
                ModItems.FLEIJA_CORE,
                ModItems.FLEIJA_IGNITER,
                ModItems.FLEIJA_KIT,
                ModItems.FLEIJA_PROPELLANT,
                ModItems.FLYWHEEL_BERYLLIUM,
                ModItems.FOODITEM,
                ModItems.FRAGMENT_ACTINIUM,
                ModItems.FRAGMENT_BORON,
                ModItems.FRAGMENT_CERIUM,
                ModItems.FRAGMENT_COBALT,
                ModItems.FRAGMENT_COLTAN,
                ModItems.FRAGMENT_LANTHANIUM,
                ModItems.FRAGMENT_METEORITE,
                ModItems.FRAGMENT_NEODYMIUM,
                ModItems.FRAGMENT_NIOBIUM,
                ModItems.FUSE,
                ModItems.FUSION_CORE,
                ModItems.FUSION_CORE_INFINITE,
                ModItems.HEV_BATTERY,
                ModItems.FUSION_SHIELD_CHLOROPHYTE,
                ModItems.FUSION_SHIELD_DESH,
                ModItems.FUSION_SHIELD_TUNGSTEN,
                ModItems.FUSION_SHIELD_VAPORWAVE,
                ModItems.GADGET_CORE,
                ModItems.GADGET_KIT,
                ModItems.GADGET_WIREING,
                ModItems.GAS_MASK,
                ModItems.GAS_MASK_FILTER,
                ModItems.GAS_MASK_FILTER_COMBO,
                ModItems.GAS_MASK_FILTER_MONO,
                ModItems.GAS_MASK_FILTER_PISS,
                ModItems.GAS_MASK_FILTER_RAG,
                ModItems.GAS_MASK_M65,
                ModItems.GAS_MASK_MONO,
                ModItems.GAS_MASK_OLDE,
                ModItems.GAS_TESTER,
                ModItems.GEAR_LARGE,
                ModItems.GEM_RAD,
                ModItems.GEM_SODALITE,
                ModItems.GEM_TANTALIUM,
                ModItems.GEM_VOLCANIC,
                ModItems.GENERATOR_FRONT,
                ModItems.GENERATOR_STEEL,
                ModItems.GLOWING_STEW,
                ModItems.GLYPHID_MEAT,
                ModItems.GLYPHID_MEAT_GRILLED,
                ModItems.GOGGLES,
                // gun_fireext / gun_pa_ranged sind SEDNA-Waffen (BEWLR) -> generateSednaWeaponItemModels()
                ModItems.GUN_KIT_1,
                ModItems.GUN_KIT_2,
                ModItems.HAND_DRILL,
                ModItems.HAND_DRILL_DESH,
                // Все 3D OBJ/NMesh силовые костюмы и химкостюмы (yellow/red/grey) генерируются
                // через register3dArmorModels() с parent builtin/entity для ArmorItemRenderer.
                // Здесь остаются только киты и 2D PAA-комплект.
                ModItems.HAZMAT_GREY_KIT,
                ModItems.HAZMAT_KIT,
                ModItems.HAZMAT_PAA_BOOTS,
                ModItems.HAZMAT_PAA_HELMET,
                ModItems.HAZMAT_PAA_LEGS,
                ModItems.HAZMAT_PAA_PLATE,
                ModItems.HAZMAT_RED_KIT,
                ModItems.HEAVY_COMPONENT,
                ModItems.HOLOTAPE_DAMAGED,
                ModItems.HORSESHOE_MAGNET,
                ModItems.HULL_BIG_ALUMINIUM,
                ModItems.HULL_BIG_STEEL,
                ModItems.HULL_BIG_TITANIUM,
                ModItems.HULL_SMALL_ALUMINIUM,
                ModItems.HULL_SMALL_STEEL,
                ModItems.ICF_PELLET_DEPLETED,
                ModItems.ICF_PELLET_EMPTY,
                ModItems.INDUSTRIAL_MAGNET,
                ModItems.INJECTOR_5HTP,
                ModItems.INJECTOR_KNIFE,
                ModItems.INK,
                ModItems.INSERT_DOXIUM,
                ModItems.INSERT_DU,
                ModItems.INSERT_ERA,
                ModItems.INSERT_ESAPI,
                ModItems.INSERT_GHIORSIUM,
                ModItems.INSERT_KEVLAR,
                ModItems.INSERT_POLONIUM,
                ModItems.INSERT_SAPI,
                ModItems.INSERT_STEEL,
                ModItems.INSERT_XSAPI,
                ModItems.INSERT_YHARONITE,
                ModItems.IV_BLOOD,
                ModItems.IV_EMPTY,
                ModItems.IV_XP,
                ModItems.IV_XP_EMPTY,
                ModItems.JACKT,
                ModItems.JACKT2,
                ModItems.JETPACK_BOOST,
                ModItems.JETPACK_BREAK,
                ModItems.JETPACK_FLY,
                ModItems.JETPACK_TANK,
                ModItems.JETPACK_VECTOR,
                ModItems.JOURNAL_BJ,
                ModItems.JOURNAL_PIP,
                ModItems.JOURNAL_SILVER,
                ModItems.KEY,
                ModItems.KEY_FAKE,
                ModItems.KEY_KIT,
                ModItems.KEY_RED,
                ModItems.KEY_RED_CRACKED,
                ModItems.LASER_CRYSTAL_BISMUTH,
                ModItems.LASER_CRYSTAL_CMB,
                ModItems.LASER_CRYSTAL_CO2,
                ModItems.LASER_CRYSTAL_DIGAMMA,
                ModItems.LASER_CRYSTAL_DNT,
                ModItems.LAUNCH_CODE,
                ModItems.LAUNCH_CODE_PIECE,
                ModItems.LAUNCH_KEY,
                ModItems.LEMON,
                ModItems.LINKER,
                ModItems.LIQUIDATOR_LEGS,
                ModItems.LIQUIDATOR_PLATE,
                ModItems.LITHIUM,
                ModItems.LODESTONE,
                ModItems.LOOP_STEW,
                ModItems.LOOPS,
                ModItems.LOOT_10,
                ModItems.LOOT_15,
                ModItems.LOOT_MISC,
                ModItems.MAN_KIT,
                ModItems.MASK_OF_INFAMY,
                ModItems.MASK_PISS,
                ModItems.MASK_RAG,
                ModItems.MECH_KEY,
                ModItems.MED_BAG,
                ModItems.MED_IPECAC,
                ModItems.MED_PTSD,
                ModItems.MED_SCHIZOPHRENIA,
                ModItems.CHEESE_QUESADILLA,
                ModItems.FMN,
                ModItems.FIVE_HTP,
                ModItems.FLASK_INFUSION,
                ModItems.APPLE_SCHRABIDIUM_1,
                ModItems.APPLE_SCHRABIDIUM_2,
                ModItems.APPLE_LEAD_1,
                ModItems.APPLE_LEAD_2,
                ModItems.TEM_FLAKES_1,
                ModItems.TEM_FLAKES_2,
                ModItems.MEDAL_LIQUIDATOR,
                ModItems.MELTDOWN_TOOL,
                ModItems.METEOR_CHARM,
                ModItems.METEOR_REMOTE,
                ModItems.MIKE_COOLING_UNIT,
                ModItems.MIKE_CORE,
                ModItems.MIKE_DEUT,
                ModItems.MIKE_KIT,
                ModItems.MIRROR_TOOL,
                ModItems.MISSILE_CARRIER,
                ModItems.MISSILE_ENDO,
                ModItems.MISSILE_EXO,
                ModItems.MISSILE_KIT,
                ModItems.MORNING_GLORY,
                ModItems.MUCHO_MANGO,
                ModItems.MULTI_KIT,
                ModItems.N2_CHARGE,
                ModItems.NEUTRINO_LENS,
                ModItems.NIGHT_VISION,
                ModItems.NITRA,
                ModItems.NITRA_SMALL,
                ModItems.NO9,
                ModItems.HAT,
                ModItems.NOTHING,
                ModItems.NUCLEAR_WASTE,
                ModItems.NUCLEAR_WASTE_LONG,
                ModItems.NUCLEAR_WASTE_LONG_DEPLETED,
                ModItems.NUCLEAR_WASTE_PEARL,
                ModItems.NUCLEAR_WASTE_SHORT,
                ModItems.NUCLEAR_WASTE_SHORT_DEPLETED,
                ModItems.NUCLEAR_WASTE_VITRIFIED,
                ModItems.NUGGET,
                ModMaterialItems.get(ModMaterials.ACTINIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AM241, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AM242, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AM_MIX, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AMERICIUM_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.ARSENIC, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AU198, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AUSTRALIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AUSTRALIUM_GREATER, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.AUSTRALIUM_LESSER, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.BERYLLIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.BISMUTH, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.CO60, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.COBALT, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.DESH, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.DINEUTRONIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.EUPHEMIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.GH336, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.HES, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.LEAD, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.LES_FUEL, MaterialShape.NUGGET),
                ModItems.NUGGET_MERCURY,
                ModMaterialItems.get(ModMaterials.MOX_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.NEPTUNIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.NEPTUNIUM_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.NIOBIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.OSMIRIDIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PB209, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.POLONIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM238, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM239, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM240, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PLUTONIUM241, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.PU_MIX, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.RA226, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.SCHRABIDIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.SCHRABIDIUM_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.SOLINIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.SR90, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.TECHNETIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.THORIUM232, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.THORIUM_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.URANIUM233, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.URANIUM235, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.URANIUM238, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.URANIUM, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.URANIUM_FUEL, MaterialShape.NUGGET),
                ModMaterialItems.get(ModMaterials.ZIRCONIUM, MaterialShape.NUGGET),
                ModItems.NUKE_ADVANCED_KIT,
                ModItems.NUKE_COMMERCIALLY_KIT,
                ModItems.NUKE_ELECTRIC_KIT,
                ModItems.NUKE_STARTER_KIT,
                ModItems.ORE_BEDROCK,
                ModItems.ORE_CENTRIFUGED,
                ModItems.ORE_CLEANED,
                ModItems.ORE_DEEPCLEANED,
                ModItems.ORE_DENSITY_SCANNER,
                ModItems.ORE_ENRICHED,
                ModItems.ORE_NITRATED,
                ModItems.ORE_NITROCRYSTALLINE,
                ModItems.ORE_PURIFIED,
                ModItems.ORE_RADCLEANED,
                ModItems.ORE_SEARED,
                ModItems.ORE_SEPARATED,
                ModItems.OVERFUSE,
                ModItems.PAA_LEGS,
                ModItems.PAA_PLATE,
                ModItems.PADLOCK,
                ModItems.PADLOCK_REINFORCED,
                ModItems.PADLOCK_RUSTY,
                ModItems.PADLOCK_UNBREAKABLE,
                ModItems.PADS_RUBBER,
                ModItems.PADS_SLIME,
                ModItems.PADS_STATIC,
                ModItems.PANCAKE,
                ModItems.PART_BARREL_HEAVY,
                ModItems.PART_BARREL_LIGHT,
                ModItems.PART_GRIP,
                ModItems.PART_MECHANISM,
                ModItems.PART_RECEIVER_HEAVY,
                ModItems.PART_RECEIVER_LIGHT,
                ModItems.PART_STOCK,
                ModItems.KEY_PIN,
                ModItems.PARTICLE_AMAT,
                ModItems.PARTICLE_ASCHRAB,
                ModItems.PARTICLE_COPPER,
                ModItems.PARTICLE_DARK,
                ModItems.PARTICLE_DIGAMMA,
                ModItems.PARTICLE_EMPTY,
                ModItems.PARTICLE_HIGGS,
                ModItems.PARTICLE_HYDROGEN,
                ModItems.PARTICLE_LEAD,
                ModItems.PARTICLE_LUTECE,
                ModItems.PARTICLE_MUON,
                ModItems.PARTICLE_SPARKTICLE,
                ModItems.PARTICLE_STRANGE,
                ModItems.PARTICLE_TACHYON,
                ModItems.PARTS_LEGENDARY,
                ModItems.PEAS,
                ModItems.PEDESTAL_STEEL,
                ModItems.PELLET_ANTIMATTER,
                ModItems.PELLET_CLUSTER,
                ModItems.PELLET_GAS,
                ModItems.PELLET_RTG,
                ModItems.PELLET_RTG_ACTINIUM,
                ModItems.PELLET_RTG_AMERICIUM,
                ModItems.PELLET_RTG_BERKELIUM,
                ModItems.PELLET_RTG_COBALT,
                ModItems.PELLET_RTG_GOLD,
                ModItems.PELLET_RTG_LEAD,
                ModItems.PELLET_RTG_POLONIUM,
                ModItems.PELLET_RTG_RADIUM,
                ModItems.PELLET_RTG_STRONTIUM,
                ModItems.PELLET_RTG_WEAK,
                ModItems.PELLET_RTG_DEPLETED_BISMUTH,
                ModItems.PELLET_RTG_DEPLETED_LEAD,
                ModItems.PELLET_RTG_DEPLETED_MERCURY,
                ModItems.PELLET_RTG_DEPLETED_NEPTUNIUM,
                ModItems.PELLET_RTG_DEPLETED_NICKEL,
                ModItems.PELLET_RTG_DEPLETED_ZIRCONIUM,
                ModItems.PHOTO_PANEL,
                ModItems.PILE_ROD_BORON,
                ModItems.PILE_ROD_DETECTOR,
                ModItems.PILE_ROD_LITHIUM,
                ModItems.PILE_ROD_PLUTONIUM,
                ModItems.PILE_ROD_PU239,
                ModItems.PILE_ROD_SOURCE,
                ModItems.PILE_ROD_URANIUM,
                ModItems.PILL_HERBAL,
                ModItems.PILL_IODINE,
                ModItems.PILL_RED,
                ModItems.RADX,
                ModItems.PA_COIL_GOLD,
                ModItems.PA_COIL_NIOBIUM,
                ModItems.PA_COIL_BSCCO,
                ModItems.PA_COIL_CHLOROPHYTE,
                ModItems.PIN,
                ModItems.PIPES_STEEL,
                ModItems.PISTON_SELENIUM,
                ModItems.PISTON_SET_DESH,
                ModItems.PISTON_SET_DURA,
                ModItems.PISTON_SET_STARMETAL,
                ModItems.PISTON_SET_STEEL,
                ModItems.PLAN_C,
                ModItems.PLASTIC_BAG,
                ModItems.PLATE_ALUMINIUM,
                ModMaterialItems.get(ModMaterials.POLYMER, MaterialShape.PLATE),
                ModItems.POLAROID,
                ModItems.POLLUTION_DETECTOR,
                ModItems.POWER_NET_TOOL,
                ModItems.PROTECTION_CHARM,
                ModItems.PROTOTYPE_KIT,
                ModItems.PUDDING,
                ModItems.PWR_PRINTER,
                ModItems.QUARTZ_PLUTONIUM,
                ModItems.RADAR_LINKER,
                ModItems.RAG,
                ModItems.RAG_DAMP,
                ModItems.RAG_PISS,
                ModItems.RBMK_FUEL_BALEFIRE,
                ModItems.RBMK_FUEL_BALEFIRE_GOLD,
                ModItems.RBMK_FUEL_FLASHLEAD,
                ModItems.RBMK_FUEL_HEA241,
                ModItems.RBMK_FUEL_HEA242,
                ModItems.RBMK_FUEL_HEAUS,
                ModItems.RBMK_FUEL_HEN,
                ModItems.RBMK_FUEL_HEP241,
                ModItems.RBMK_FUEL_HES,
                ModItems.RBMK_FUEL_HEU233,
                ModItems.RBMK_FUEL_LEA,
                ModItems.RBMK_FUEL_LEAUS,
                ModItems.RBMK_FUEL_LES,
                ModItems.RBMK_FUEL_MEA,
                ModItems.RBMK_FUEL_MEN,
                ModItems.RBMK_FUEL_MEP,
                ModItems.RBMK_FUEL_MES,
                ModItems.RBMK_FUEL_MEU,
                ModItems.RBMK_FUEL_PO210BE,
                ModItems.RBMK_FUEL_PU238BE,
                ModItems.RBMK_FUEL_RA226BE,
                ModItems.RBMK_FUEL_THMEU,
                ModItems.RBMK_FUEL_UEU,
                ModItems.RBMK_FUEL_UZH,
                ModItems.RBMK_FUEL_ZFB_AM_MIX,
                ModItems.RBMK_FUEL_ZFB_BISMUTH,
                ModItems.RBMK_FUEL_ZFB_PU241,
                ModItems.RBMK_TOOL,
                ModItems.REACHER,
                ModItems.REACTOR_CORE,
                ModItems.REACTOR_SENSOR,
                ModItems.REBAR_PLACER,
                ModItems.RING_PULL,
                ModItems.RING_STARMETAL,
                ModItems.ROBES_BOOTS,
                ModItems.ROBES_HELMET,
                ModItems.ROBES_LEGS,
                ModItems.ROBES_PLATE,
                ModItems.ROCKET_FUEL,
                ModItems.ROD_DUAL_EMPTY,
                ModItems.ROD_EMPTY,
                ModItems.ROD_QUAD_EMPTY,
                ModItems.RTG_UNIT,
                ModItems.RTTY_PAGER,
                ModItems.RTTY_DESIGNATOR,
                ModItems.RUNE_BLANK,
                ModItems.RUNE_DAGAZ,
                ModItems.RUNE_HAGALAZ,
                ModItems.RUNE_ISA,
                ModItems.RUNE_JERA,
                ModItems.RUNE_THURISAZ,
                ModItems.SAFETY_FUSE,
                ModItems.SAT_CHIP,
                ModItems.SAT_COORD,
                ModItems.SAT_DESIGNATOR,
                ModItems.SAT_GERALD,
                ModItems.SAT_HEAD_SCANNER,
                ModItems.SAT_INTERFACE,
                ModItems.SAT_LUNAR_MINER,
                ModItems.SAT_MINER,
                ModItems.SAT_FOEQ,
                ModItems.SAT_SCANNER,
                ModItems.SAT_RELAY,
                ModItems.SAWBLADE,
                ModItems.SCHNITZEL_VEGAN,
                ModItems.SCHRABIDIUM_BOOTS,
                ModItems.SCHRABIDIUM_HELMET,
                ModItems.SCHRABIDIUM_LEGS,
                ModItems.SCHRABIDIUM_PLATE,
                ModItems.SCHRABIDIUM_SHOVEL,
                ModItems.SCHRABIDIUM_SWORD,
                ModMaterialItems.get(ModMaterials.SCRAP_PLASTIC, MaterialShape.SCRAP),
                ModItems.SCRAPS,
                ModItems.SCREWDRIVER_DESH,
                ModItems.SCRUMPY,
                ModItems.SECURITY_LEGS,
                ModItems.SECURITY_PLATE,
                ModItems.SEG_10,
                ModItems.SEG_15,
                ModItems.SEG_20,
                ModItems.SERUM,
                ModItems.SERVO_SET,
                ModItems.SERVO_SET_DESH,
                ModItems.SETTINGS_TOOL,
                ModItems.SHACKLES,
                ModItems.SHIMMER_AXE_HEAD,
                ModItems.SHIMMER_HANDLE,
                ModItems.SHIMMER_HEAD,
                ModItems.SINGULARITY,
                ModItems.SIOX,
                ModItems.SIPHON,
                ModItems.SOLID_FUEL,
                ModItems.SOLID_FUEL_BF,
                ModItems.SOLID_FUEL_PRESTO,
                ModItems.SOLID_FUEL_PRESTO_BF,
                ModItems.SOLID_FUEL_PRESTO_TRIPLET,
                ModItems.SOLID_FUEL_PRESTO_TRIPLET_BF,
                ModItems.SOLINIUM_CORE,
                ModItems.SOLINIUM_IGNITER,
                ModItems.SOLINIUM_KIT,
                ModItems.SOLINIUM_PROPELLANT,
                ModItems.SPAWN_DUCK,
                ModItems.SPAWN_UFO,
                ModItems.SPAWN_WORM,
                ModItems.SPHERE_STEEL,
                ModItems.SPIDER_MILK,
                ModItems.SPONGEBOB_MACARONI,
                ModItems.STAMP_357,
                ModItems.STAMP_44,
                ModItems.STAMP_50,
                ModItems.STAMP_9,
                ModItems.STARMETAL_LEGS,
                ModItems.STARMETAL_PLATE,
                ModItems.STATIC_SANDWICH,
                ModItems.STEALTH_BOY,
                ModItems.STEEL_LEGS,
                ModItems.STEEL_PLATE,
                ModItems.STICK_C4,
                ModItems.STICK_DYNAMITE,
                ModItems.STICK_DYNAMITE_FISHING,
                ModItems.STICK_SEMTEX,
                ModItems.STICK_TNT,
                ModItems.SURVEY_SCANNER,
                ModItems.TANK_STEEL,
                ModItems.TEM_FLAKES,
                ModItems.THERMO_ELEMENT,
                ModItems.THRUSTER_NUCLEAR,
                ModItems.TITANIUM_FILTER,
                ModItems.TITANIUM_LEGS,
                ModItems.TITANIUM_PLATE,
                ModItems.TRINITITE,
                ModItems.TSAR_CORE,
                ModItems.TSAR_KIT,
                ModItems.TURBINE_TUNGSTEN,
                ModItems.TURRET_CHIP,
                ModItems.TWINKIE,
                ModItems.UNDEFINED,
                ModItems.WAND_S,
                ModItems.WARHEAD_INCENDIARY_LARGE,
                ModItems.WASTE_MOX,
                ModItems.WASTE_PLATE_MOX,
                ModItems.WASTE_PLATE_PU238BE,
                ModItems.WASTE_PLATE_RA226BE,
                ModItems.WASTE_PLATE_SA326,
                ModItems.WASTE_PLUTONIUM,
                ModItems.WASTE_SCHRABIDIUM,
                ModItems.WASTE_THORIUM,
                ModItems.WASTE_URANIUM,
                ModItems.WASTE_ZFB_MOX,
                ModItems.WATCH,
                ModItems.WD40,
                ModItems.WILD_P,
                ModItems.WINGS_LIMP,
                ModItems.WINGS_MURK,
                ModItems.WIRING_RED_COPPER,
                ModItems.WRENCH,
                ModItems.XANAX,
                ModItems.ZIRCONIUM_LEGS
        ).forEach(this::simpleItem);
        // DETONATOR_DE: ItemDrop().setFull3D() im Original (ModItems.java:3820) -> handheld statt generated
        handheldItem(ModItems.DETONATOR_DE);
        // vI: Grosses Zahnrad/Saegeblatt drehen sich im Original-Inventar (ItemRenderLibrary) -> BEWLR AnimatedPartItemRenderer
        builtinEntityItem("gear_large");
        builtinEntityItem("sawblade");

        // Заглушки хвоста вкладки Parts (id 4502+)
        java.util.List.of(
                ModItems.BOLT,
                ModItems.CASING,
                ModItems.CHEMICAL_DYE,
                ModItems.CIRCUIT,
                ModItems.CRAYON,
                ModItems.ITEM_EXPENSIVE,
                ModItems.PART_GENERIC,
                ModItems.PELLET_BUCKSHOT,
                ModItems.PELLET_CHARGED,
                ModItems.PIPE,
                ModItems.PLANT_ITEM,
                ModItems.PLATE_WELDED,
                ModItems.SHELL,
                ModItems.UPGRADE_MUFFLER,
                ModItems.UPGRADE_TEMPLATE,
                ModItems.PILE_ROD_RA226BE,
                ModItems.PILE_ROD_PO210BE,
                ModItems.PILE_ROD_ZR,
                ModItems.PILE_ROD_NU,
                ModItems.PILE_ROD_MK2_PU239,
                ModItems.PILE_ROD_RGP,
                ModItems.PILE_ROD_WASTE,
                ModItems.PILE_ROD_THORIUM,
                ModItems.PILE_ROD_THORIUM_FUEL,
                ModItems.UPGRADE_RADIUS,
                ModItems.UPGRADE_HEALTH,
                ModItems.WASTE_NATURAL_URANIUM,
                ModItems.WASTE_U233,
                ModItems.WASTE_U235,
                ModItems.WIRE_DENSE
        ).forEach(this::simpleItem);

        // Заглушки хвоста вкладки Parts (id 4502+)
        java.util.List.of(
                ModItems.BOLT,
                ModItems.CASING,
                ModItems.CHEMICAL_DYE,
                ModItems.CIRCUIT,
                ModItems.CRAYON,
                ModItems.ITEM_EXPENSIVE,
                ModItems.PART_GENERIC,
                ModItems.PELLET_BUCKSHOT,
                ModItems.PELLET_CHARGED,
                ModItems.PIPE,
                ModItems.PLANT_ITEM,
                ModItems.PLATE_WELDED,
                ModItems.SHELL,
                ModItems.UPGRADE_MUFFLER,
                ModItems.UPGRADE_TEMPLATE,
                ModItems.PILE_ROD_RA226BE,
                ModItems.PILE_ROD_PO210BE,
                ModItems.PILE_ROD_ZR,
                ModItems.PILE_ROD_NU,
                ModItems.PILE_ROD_MK2_PU239,
                ModItems.PILE_ROD_RGP,
                ModItems.PILE_ROD_WASTE,
                ModItems.UPGRADE_RADIUS,
                ModItems.UPGRADE_HEALTH,
                ModItems.WASTE_NATURAL_URANIUM,
                ModItems.WASTE_U233,
                ModItems.WASTE_U235,
                ModItems.WIRE_DENSE
        ).forEach(this::simpleItem);

        // Bedrock Ore Progression: Rohprodukt + alle 156 Veredelungsstufen (Grade x Type)
        simpleItem(ModItems.BEDROCK_ORE_BASE);
        ModItems.BEDROCK_ORE_ALL_VARIANTS.forEach(this::simpleItem);

        // Заглушки диапазона вкладки Parts (id 4098–4500, раздел C отчёта parts_tab_report.md):
        // текстуры лежат в textures/item/<registry>.png (мета-текстуры оригинала с точкой переименованы в snake_case).
        java.util.List.of(
                ModItems.INGOT_HES, ModItems.INGOT_LES,
                ModItems.INGOT_REDSTONE, ModItems.INGOT_BORAX, ModItems.INGOT_SODIUM, ModItems.INGOT_SLAG,
                ModItems.COAL_COKE, ModItems.LIGNITE_COKE,
                ModItems.COAL_BRIQUETTE, ModItems.LIGNITE_BRIQUETTE, ModItems.SAWDUST_BRIQUETTE,
                ModItems.NITER, ModItems.POWDER_COLTAN_PURE, ModItems.POWDER_TEKTITE,
                ModItems.POWDER_IMPURE_OSMIRIDIUM, ModItems.POWDER_CHLOROPHYTE, ModItems.POWDER_TCALLOY,
                ModItems.POWDER_POISON, ModItems.MOONSTONE
        ).forEach(this::simpleItem);
        // Фрагменты бедрок-руды: в оригинале одна базовая текстура bedrock_ore_fragment.png (скопирована на каждое имя).
        for (RegistrySupplier<Item> fragment : java.util.List.of(
                ModItems.BEDROCK_ORE_FRAGMENT_COAL, ModItems.BEDROCK_ORE_FRAGMENT_LIGNITE,
                ModItems.BEDROCK_ORE_FRAGMENT_IRON, ModItems.BEDROCK_ORE_FRAGMENT_GOLD,
                ModItems.BEDROCK_ORE_FRAGMENT_REDSTONE, ModItems.BEDROCK_ORE_FRAGMENT_BAUXITE,
                ModItems.BEDROCK_ORE_FRAGMENT_CRYOLITE, ModItems.BEDROCK_ORE_FRAGMENT_ILMENITE, ModItems.BEDROCK_ORE_FRAGMENT_URANIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_U238, ModItems.BEDROCK_ORE_FRAGMENT_PO210,
                ModItems.BEDROCK_ORE_FRAGMENT_TC99, ModItems.BEDROCK_ORE_FRAGMENT_TITANIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_TUNGSTEN, ModItems.BEDROCK_ORE_FRAGMENT_ALUMINIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_BISMUTH, ModItems.BEDROCK_ORE_FRAGMENT_NEODYMIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_NIOBIUM, ModItems.BEDROCK_ORE_FRAGMENT_BERYLLIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_COBALT, ModItems.BEDROCK_ORE_FRAGMENT_BORON,
                ModItems.BEDROCK_ORE_FRAGMENT_BORAX, ModItems.BEDROCK_ORE_FRAGMENT_ZIRCONIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_SODIUM, ModItems.BEDROCK_ORE_FRAGMENT_STRONTIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_LITHIUM, ModItems.BEDROCK_ORE_FRAGMENT_SULFUR,
                ModItems.BEDROCK_ORE_FRAGMENT_FLUORITE, ModItems.BEDROCK_ORE_FRAGMENT_CHLOROCALCITE,
                ModItems.BEDROCK_ORE_FRAGMENT_CINNABAR, ModItems.BEDROCK_ORE_FRAGMENT_SILICON,
                ModItems.BEDROCK_ORE_FRAGMENT_RARE_EARTH,
                // Дозарегистрированные 13 фрагментов (серый шаблон + ItemColor-тинт в ClientSetup).
                ModItems.BEDROCK_ORE_FRAGMENT_DIAMOND, ModItems.BEDROCK_ORE_FRAGMENT_THORIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_RA226, ModItems.BEDROCK_ORE_FRAGMENT_COPPER,
                ModItems.BEDROCK_ORE_FRAGMENT_LEAD, ModItems.BEDROCK_ORE_FRAGMENT_TANTALIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_EMERALD, ModItems.BEDROCK_ORE_FRAGMENT_LANTHANIUM,
                ModItems.BEDROCK_ORE_FRAGMENT_SODALITE, ModItems.BEDROCK_ORE_FRAGMENT_KNO,
                ModItems.BEDROCK_ORE_FRAGMENT_PHOSPHORUS, ModItems.BEDROCK_ORE_FRAGMENT_MOLYSITE,
                ModItems.BEDROCK_ORE_FRAGMENT_ASBESTOS)) {
            simpleItem(fragment);
        }

        // audit4: Original setFull3D() -> in der Hand wie ein Werkzeug (item/handheld) gehalten.
        for (String id : new String[] {
                "anchor_remote", "arc_electrode", "arc_electrode_burnt_desh", "arc_electrode_burnt_graphite", "arc_electrode_burnt_lanthanium",
                "arc_electrode_burnt_saturnite", "bomb_caller", "cotton_candy", "defuser", "designator_range",
                "detonator", "detonator_de", "detonator_deadman", "meteor_remote", "multi_detonator",
                "reacher", "sat_designator", "screwdriver_desh", "wand_s"
        }) {
            if (generatedModels.containsKey(modLoc("item/" + id)))
                getBuilder(id).parent(new ModelFile.UncheckedModelFile("minecraft:item/handheld"));
        }

        register3dArmorModels();

        logReferenceSummary();
    };

    /**
     * Generates {@code minecraft:builtin/entity} item models for all 73 3D OBJ/NMesh armor pieces
     * so inventory slots, ground drops, item frames, and hands render via {@code ArmorItemRenderer}.
     * Display transforms are omitted intentionally because {@code ArmorItemRenderer} applies normalized
     * bounds and per-context transforms directly without interference from legacy JSON transforms.
     */
    private void register3dArmorModels() {
        for (RegistrySupplier<Item> supplier : java.util.List.of(
                ModItems.T51_HELMET, ModItems.T51_PLATE, ModItems.T51_LEGS, ModItems.T51_BOOTS,
                ModItems.AJR_HELMET, ModItems.AJR_PLATE, ModItems.AJR_LEGS, ModItems.AJR_BOOTS,
                ModItems.AJRO_HELMET, ModItems.AJRO_PLATE, ModItems.AJRO_LEGS, ModItems.AJRO_BOOTS,
                ModItems.BISMUTH_HELMET, ModItems.BISMUTH_PLATE, ModItems.BISMUTH_LEGS, ModItems.BISMUTH_BOOTS,
                ModItems.DNS_HELMET, ModItems.DNS_PLATE, ModItems.DNS_LEGS, ModItems.DNS_BOOTS,
                ModItems.BJ_HELMET, ModItems.BJ_PLATE, ModItems.BJ_PLATE_JETPACK, ModItems.BJ_LEGS, ModItems.BJ_BOOTS,
                ModItems.STEAMSUIT_HELMET, ModItems.STEAMSUIT_PLATE, ModItems.STEAMSUIT_LEGS, ModItems.STEAMSUIT_BOOTS,
                ModItems.DIESELSUIT_HELMET, ModItems.DIESELSUIT_PLATE, ModItems.DIESELSUIT_LEGS, ModItems.DIESELSUIT_BOOTS,
                ModItems.FAU_HELMET, ModItems.FAU_PLATE, ModItems.FAU_LEGS, ModItems.FAU_BOOTS,
                ModItems.ENVSUIT_HELMET, ModItems.ENVSUIT_PLATE, ModItems.ENVSUIT_LEGS, ModItems.ENVSUIT_BOOTS,
                ModItems.HEV_HELMET, ModItems.HEV_PLATE, ModItems.HEV_LEGS, ModItems.HEV_BOOTS,
                ModItems.NCRPA_HELMET, ModItems.NCRPA_PLATE, ModItems.NCRPA_LEGS, ModItems.NCRPA_BOOTS,
                ModItems.RPA_HELMET, ModItems.RPA_PLATE, ModItems.RPA_LEGS, ModItems.RPA_BOOTS,
                ModItems.TAURUN_HELMET, ModItems.TAURUN_PLATE, ModItems.TAURUN_LEGS, ModItems.TAURUN_BOOTS,
                ModItems.TRENCHMASTER_HELMET, ModItems.TRENCHMASTER_PLATE, ModItems.TRENCHMASTER_LEGS, ModItems.TRENCHMASTER_BOOTS,
                ModItems.HAZMAT_HELMET, ModItems.HAZMAT_PLATE, ModItems.HAZMAT_LEGS, ModItems.HAZMAT_BOOTS,
                ModItems.HAZMAT_HELMET_RED, ModItems.HAZMAT_PLATE_RED, ModItems.HAZMAT_LEGS_RED, ModItems.HAZMAT_BOOTS_RED,
                ModItems.HAZMAT_HELMET_GREY, ModItems.HAZMAT_PLATE_GREY, ModItems.HAZMAT_LEGS_GREY, ModItems.HAZMAT_BOOTS_GREY)) {
            String name = supplier.getId().getPath();
            ItemModelBuilder builder = getBuilder(name)
                    .parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"))
                    .guiLight(net.minecraft.client.renderer.block.model.BlockModel.GuiLight.SIDE);
            if (existingFileHelper.exists(modLoc("item/" + name),
                    net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ".png", "textures")) {
                builder.texture("particle", modLoc("item/" + name));
            }
        }
    }

    /**
     * Вспомогательный метод для генерации простой модели предмета.
     * Он предполагает, что модель имеет родителя "item/generated" и одну текстуру "layer0".
     * Это стандарт для большинства 2D предметов в Minecraft.
     * @param itemObject RegistrySupplier предмета, для которого генерируется модель.
     */

    private void simpleItem(RegistrySupplier<Item> itemObject) {
        // Получаем имя предмета из его ID (например, "uranium_ingot")
        String name = itemObject.getId().getPath();
        
        // Генерируем .json файл модели.
        // Он будет искать текстуру по пути 'assets/hbm_m/textures/item/ИМЯ_ПРЕДМЕТА.png'
        withExistingParent(name, "item/generated")
                .texture("layer0", modLoc("item/" + name));

    }
    private ItemModelBuilder simpleBlockItem(RegistrySupplier<Block> item) {
        return withExistingParent(item.getId().getPath(),
                ResourceLocation.tryParse("item/generated")).texture("layer0",
                                ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID,"item/" + item.getId().getPath()));

    }

    private ItemModelBuilder blockItemFromBlockModelMachine(RegistrySupplier<Block> block) {
        return blockItemFromBlockModelMachine(block, block.getId().getPath());
    }

    private ItemModelBuilder blockItemFromBlockModelMachine(RegistrySupplier<Block> block, String machineModelFileName) {
        String id = block.getId().getPath();
        ItemModelBuilder builder = withExistingParent(id, modLoc("block/machines/" + machineModelFileName));
        // Anvils (all 12), ammo_press and zirnox have calibrated local display; DisplayReference shifts them off-center.
        boolean skipRef = id.startsWith("anvil_") || "ammo_press".equals(id) || "zirnox".equals(id);
        // Machines baked through hbm_m:nmesh_obj (e.g. radar_screen) need the Forge-ObjModel root-transform fold,
        // otherwise the reference display is off by the rotation-pivot delta.
        JsonObject machineModel = readResourceJson("/assets/hbm_m/models/block/machines/" + machineModelFileName + ".json");
        boolean nmeshObj = machineModel != null && machineModel.has("loader")
                && "hbm_m:nmesh_obj".equals(machineModel.get("loader").getAsString());
        if (skipRef || !applyReferenceDisplay(builder, id, "block/machines/" + machineModelFileName, nmeshObj)) {
            copyBlockModelDisplay(builder, "block/machines/" + machineModelFileName);
        }
        return builder;
    }

    /**
     * Заменяет display предмета на итоговые позы из {@code data/hbm_m/display_reference.json}
     * (фрейм × тело из рендера 1.7.10, свёрнутые вокруг root-transform модели). Возвращает false,
     * если для предмета нет reference-записи, поза не выражается тройкой T·R·S или она анимируется в
     * GUI (спин/шаги) — тогда работает прежний путь.
     */
    private boolean applyReferenceDisplay(ItemModelBuilder builder, String itemName, String blockModelPath) {
        return applyReferenceDisplay(builder, itemName, blockModelPath, false);
    }

    private boolean applyReferenceDisplay(ItemModelBuilder builder, String itemName, String blockModelPath,
            boolean nmeshObjSemantics) {
        try {
            JsonObject entry = com.hbm_m.client.render.display.DisplayReference.entry(itemName);
            if (entry == null) {
                unmatchedReference.add(itemName);
                return false;
            }
            // Анимируемые позы (GUI-спин, guiSteps, анимации частей) выпекать нельзя: замороженная
            // матрица была бы видна вместо вращения. Эти предметы ведут рантайм-рендереры (Ф3).
            if (com.hbm_m.client.render.display.DisplayReference.spinsInGui(entry)
                    || !com.hbm_m.client.render.display.DisplayReference.animationOf(entry).isEmpty()) {
                animatedReference.add(itemName);
                return false;
            }
            Matrix4f rebased = new Matrix4f();
            JsonObject blockModel = readResourceJson("/assets/hbm_m/models/" + blockModelPath + ".json");
            if (blockModel != null && blockModel.has("transform") && blockModel.get("transform").isJsonObject()) {
                JsonObject transform = blockModel.getAsJsonObject("transform");
                rebased = nmeshObjSemantics
                        ? com.hbm_m.client.render.display.DisplayReference.rebasedRootTransformForgeObj(transform)
                        : com.hbm_m.client.render.display.DisplayReference.rebasedRootTransform(transform);
            }
            var display = com.hbm_m.client.render.display.DisplayReference.finalDisplay(entry, rebased);
            if (display.isEmpty()) {
                unrepresentableReference.add(itemName + " (no T·R·S triple or missing slots)");
                return false;
            }
            var transformsBuilder = builder.transforms();
            for (var e : display.entrySet()) {
                var t = e.getValue();
                transformsBuilder.transform(e.getKey())
                        .rotation(t.rotation()[0], t.rotation()[1], t.rotation()[2])
                        .translation(t.translation()[0], t.translation()[1], t.translation()[2])
                        .scale(t.scale()[0], t.scale()[1], t.scale()[2]);
            }
            return true;
        } catch (Exception e) {
            unrepresentableReference.add(itemName + " EXC " + e);
            return false;
        }
    }

    /** Diagnostics of the reference display bake, logged once at the end of the run. */
    private final java.util.List<String> unmatchedReference = new java.util.ArrayList<>();
    private final java.util.List<String> animatedReference = new java.util.ArrayList<>();
    private final java.util.List<String> unrepresentableReference = new java.util.ArrayList<>();

    private void logReferenceSummary() {
        MainRegistry.LOGGER.info("[ItemModels] display reference: unmatched={}, animated-skipped={}, unrepresentable={}",
                unmatchedReference.size(), animatedReference.size(), unrepresentableReference.size());
        if (!unmatchedReference.isEmpty()) {
            MainRegistry.LOGGER.info("[ItemModels] unmatched (kept local display): {}", unmatchedReference);
        }
        if (!animatedReference.isEmpty()) {
            MainRegistry.LOGGER.info("[ItemModels] animated (kept local display): {}", animatedReference);
        }
        if (!unrepresentableReference.isEmpty()) {
            MainRegistry.LOGGER.info("[ItemModels] unrepresentable (kept local display): {}", unrepresentableReference);
        }
    }

    @javax.annotation.Nullable
    private JsonObject readResourceJson(String path) {
        try (var in = getClass().getResourceAsStream(path)) {
            if (in == null) return null;
            return com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Forge не наследует секцию "display" item-моделью от parent-блок-модели с кастомным лоадером:
     * BlockGeometryBakingContext.getTransforms() читает только собственный "display" модели
     * (в отличие от геометрии и root-"transform", которые наследуются). Без копии item станка
     * рендерится с ItemTransforms.NO_TRANSFORMS — дефолтный GUI-масштаб 0.625, и крупные
     * OBJ-модели (bat9000 ≈ 5 блоков, chungus ≈ 15, coker = 23...) перекрывают весь слот в GUI.
     * Копируем настроенный "display" из блок-модели в сгенерированную item-модель.
     */
    private void copyBlockModelDisplay(ItemModelBuilder builder, String blockModelPath) {
        try (var in = getClass().getResourceAsStream("/assets/hbm_m/models/" + blockModelPath + ".json")) {
            if (in == null) {
                return;
            }
            JsonObject json = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("display")) {
                return;
            }
            var transformsBuilder = builder.transforms();
            for (var entry : json.getAsJsonObject("display").entrySet()) {
                ItemDisplayContext context = displayContext(entry.getKey());
                if (context == null || !entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject tr = entry.getValue().getAsJsonObject();
                var b = transformsBuilder.transform(context);
                if (tr.has("rotation") && tr.getAsJsonArray("rotation").size() == 3) {
                    JsonArray a = tr.getAsJsonArray("rotation");
                    b.rotation(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
                }
                if (tr.has("translation") && tr.getAsJsonArray("translation").size() == 3) {
                    JsonArray a = tr.getAsJsonArray("translation");
                    b.translation(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
                }
                if (tr.has("scale")) {
                    if (tr.get("scale").isJsonArray() && tr.getAsJsonArray("scale").size() == 3) {
                        JsonArray a = tr.getAsJsonArray("scale");
                        b.scale(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
                    } else if (tr.get("scale").isJsonPrimitive()) {
                        float s = tr.get("scale").getAsFloat();
                        b.scale(s, s, s);
                    }
                }
            }
        } catch (Exception e) {
            MainRegistry.LOGGER.warn("[ItemModels] failed to copy display from {}: {}", blockModelPath, e.toString());
        }
    }

    @javax.annotation.Nullable
    private static ItemDisplayContext displayContext(String jsonKey) {
        return switch (jsonKey) {
            case "thirdperson_righthand" -> ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            case "thirdperson_lefthand" -> ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            case "firstperson_righthand" -> ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
            case "firstperson_lefthand" -> ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
            case "head" -> ItemDisplayContext.HEAD;
            case "gui" -> ItemDisplayContext.GUI;
            case "ground" -> ItemDisplayContext.GROUND;
            case "fixed" -> ItemDisplayContext.FIXED;
            default -> null;
        };
    }

    /** Модель предмета с parent = hbm_m:&lt;путь&gt; (без отдельного ModBlocks, если id не совпадает с блоком). */

    /** Item-модель с родителем, который генерируется ModBlockStateProvider в этом же прогоне
     *  (EFH ещё не видит файл — используем UncheckedModelFile). */
    private ItemModelBuilder withGeneratedBlockParent(String name, String blockModelPath) {
        return getBuilder(name).parent(new ModelFile.UncheckedModelFile(modLoc(blockModelPath)));
    }

    /**
     * Item model whose geometry comes from a {@code BlockEntityWithoutLevelRenderer} instead of a
     * baked model. {@code builtin/entity} is what makes {@code BakedModel.isCustomRenderer()} true,
     * which is the only thing Forge checks before calling
     * {@code IClientItemExtensions.getCustomRenderer()} - without it the BEWLR is never asked.
     * <p>
     * {@code builtin/entity} carries no display transforms of its own (and has no parent to inherit
     * them from), so the full set has to be written out here; the values are vanilla's
     * {@code minecraft:block/block}, the same ones a chest or shulker box uses.
     */
    private ItemModelBuilder builtinEntityItem(String name) {
        return getBuilder(name)
                .parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"))
                .transforms()
                    .transform(net.minecraft.world.item.ItemDisplayContext.GUI)
                        .rotation(30, 225, 0).translation(0, 0, 0).scale(0.625f).end()
                    .transform(net.minecraft.world.item.ItemDisplayContext.GROUND)
                        .rotation(0, 0, 0).translation(0, 3, 0).scale(0.25f).end()
                    .transform(net.minecraft.world.item.ItemDisplayContext.FIXED)
                        .rotation(0, 0, 0).translation(0, 0, 0).scale(0.5f).end()
                    .transform(net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                        .rotation(75, 45, 0).translation(0, 2.5f, 0).scale(0.375f).end()
                    .transform(net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                        .rotation(75, 45, 0).translation(0, 2.5f, 0).scale(0.375f).end()
                    .transform(net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                        .rotation(0, 45, 0).translation(0, 0, 0).scale(0.4f).end()
                    .transform(net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                        .rotation(0, 225, 0).translation(0, 0, 0).scale(0.4f).end()
                .end();
    }

    /**
     * SEDNA-Waffensystem ({@link com.hbm_m.item.weapon.sedna.WeaponItems}): Waffen zeichnet der {@code GunItemRenderer}
     * (BEWLR) samt aller Original-Transformationen, daher {@code builtin/entity} ohne eigene Anzeigetransformationen.
     * Munition und Mods sind flach mit den Original-Texturen ({@code ammo_standard.<typ>.png} usw. als
     * {@code ammo_standard_<typ>.png}); {@code ammo_debug} nutzt wie im Original {@code ammo_45}.
     */
    private void generateSednaWeaponItemModels() {
        for (String gun : com.hbm_m.item.weapon.sedna.WeaponItems.GUN_NAMES) {
            getBuilder(gun).parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity"));
        }
        // vI: gun_pa_ranged hat im Original keinen Itemrenderer (nur setTextureName) -> flaches Icon statt leerem BEWLR
        simpleItemModelByName("gun_pa_ranged", "gun_pa_ranged");
        simpleItemModelByName("ammo_debug", "ammo_45");
        java.util.List<java.util.Map<? extends Enum<?>, RegistrySupplier<Item>>> maps = java.util.List.of(
                com.hbm_m.item.weapon.sedna.WeaponItems.AMMO_STANDARD,
                com.hbm_m.item.weapon.sedna.WeaponItems.AMMO_SECRET,
                com.hbm_m.item.weapon.sedna.WeaponItems.WEAPON_MOD_TEST,
                com.hbm_m.item.weapon.sedna.WeaponItems.WEAPON_MOD_GENERIC,
                com.hbm_m.item.weapon.sedna.WeaponItems.WEAPON_MOD_SPECIAL,
                com.hbm_m.item.weapon.sedna.WeaponItems.WEAPON_MOD_CALIBER);
        for (java.util.Map<? extends Enum<?>, RegistrySupplier<Item>> map : maps) {
            for (RegistrySupplier<Item> sup : map.values()) {
                String id = sup.getId().getPath();
                simpleItemModelByName(id, id);
            }
        }
    }

    private void itemModelFromBlockResourcePath(String itemModelName, String pathUnderModWithoutNamespace) {
        withExistingParent(itemModelName, modLoc(pathUnderModWithoutNamespace));
    }

    private void handheldItem(RegistrySupplier<Item> itemObject) {
        String name = itemObject.getId().getPath();
        withExistingParent(name, "item/handheld").texture("layer0", modLoc("item/" + name));
    }

    /**
     * 1.7-IItemRenderer, der INVENTORY nicht behandelt (ItemRenderGavel/Shim/RedstoneSword): im Inventar das flache
     * Symbol, sonst {@code builtin/entity} fuer den BEWLR ({@code GunItemRenderer}).
     */
    private void legacyRendererItem(String name, ResourceLocation icon) {
        getBuilder(name)
                .guiLight(net.minecraft.client.renderer.block.model.BlockModel.GuiLight.FRONT)
                .texture("particle", icon)
                .customLoader(net.minecraftforge.client.model.generators.loaders.SeparateTransformsModelBuilder::begin)
                .base(nested().parent(new ModelFile.UncheckedModelFile("minecraft:builtin/entity")).texture("particle", icon))
                .perspective(net.minecraft.world.item.ItemDisplayContext.GUI,
                        nested().parent(new ModelFile.UncheckedModelFile("minecraft:item/handheld")).texture("layer0", icon))
                .end();
    }

    private void crystalItem(RegistrySupplier<Item> itemObject) {
        String name = itemObject.getId().getPath();
        withExistingParent(name, "item/generated").texture("layer0", modLoc("item/crystall/" + name));
    }

    /** item/generated, текстура hbm_m:item/&lt;texturePathUnderItem&gt; */
    private void simpleItemModelByName(String modelName, String texturePathUnderItem) {
        withExistingParent(modelName, "item/generated").texture("layer0", modLoc("item/" + texturePathUnderItem));
    }

    private ItemModelBuilder blockItemFromBlockModelBomb(RegistrySupplier<Block> block) {
        String path = "block/bomb/" + block.getId().getPath();
        ItemModelBuilder builder = withExistingParent(block.getId().getPath(), modLoc(path));
        // Bomb models bake through hbm_m:nmesh_obj (Forge ObjModel semantics: origin pivot +
        // center-to-corner rebase). Without the matching fold the reference display is off by the
        // rotation-pivot delta (bomb_multi: half a block up and out of its slot).
        if (!applyReferenceDisplay(builder, block.getId().getPath(), path, true)) {
            copyBlockModelDisplay(builder, path);
        }
        return builder;
    }

    private ItemModelBuilder blockItemFromBlockModel(RegistrySupplier<Block> block) {
        ItemModelBuilder builder = withExistingParent(block.getId().getPath(), modLoc("block/" + block.getId().getPath()));
        copyBlockModelDisplay(builder, "block/" + block.getId().getPath());
        return builder;
    }

    /**
     * blockItemFromBlockModel для моделей вне block/machines, но с приоритетом reference-поз
     * 1.7.10 (те же правила, что в {@link #blockItemFromBlockModelMachine}): display
     * выпекается из display_reference.json, свёрнутый вокруг root-transform блок-модели;
     * без reference-записи работает прежний путь (локальный display из блок-модели).
     */
    private ItemModelBuilder blockItemFromBlockModelReference(RegistrySupplier<Block> block) {
        String path = "block/" + block.getId().getPath();
        ItemModelBuilder builder = withExistingParent(block.getId().getPath(), modLoc(path));
        if (!applyReferenceDisplay(builder, block.getId().getPath(), path)) {
            copyBlockModelDisplay(builder, path);
        }
        return builder;
    }
    
    private void ingotItem(RegistrySupplier<Item> itemObject) {
        // 1. Получаем регистрационное имя (например, "uranium_ingot")
        String registrationName = itemObject.getId().getPath();
        // Original-ID ingot_aluminium (MaterialShape.itemId): Textur item/ingot_aluminium wie im Original
        if (registrationName.startsWith("ingot_")) {
            withExistingParent(registrationName, "item/generated").texture("layer0", modLoc("item/" + registrationName));
            return;
        }
        
        // 2. Получаем базовое имя (например, "uranium")
        String baseName = registrationName.replace("_ingot", "");

        // 3. Формируем ИМЯ ФАЙЛА ТЕКСТУРЫ (например, "ingot_uranium")
        String textureFileName = "ingot_" + baseName;
        
        // Генерируем .json файл модели
        // Имя файла модели совпадает с регистрационным именем
        withExistingParent(registrationName, "item/generated")
                // Путь к текстуре теперь использует правильное имя файла и подпапку
                .texture("layer0", modLoc("item/ingot/" + textureFileName));
    }

    private void powdersItem(RegistrySupplier<Item> itemObject) {
        String registrationName = itemObject.getId().getPath();
        String baseName = registrationName.replace("_powder", "");
        String textureFileName = "powder_" + baseName;
        withExistingParent(registrationName, "item/generated")
                .texture("layer0", modLoc("item/powders/" + textureFileName));
    }

    private void tinyPowderItem(RegistrySupplier<Item> itemObject) {
        String registrationName = itemObject.getId().getPath();
        String baseName = registrationName.replace("_powder_tiny", "");
        String textureFileName = "powder_" + baseName + "_tiny";
        withExistingParent(registrationName, "item/generated")
                .texture("layer0", modLoc("item/powders/tiny/" + textureFileName));
    }

    private void powderTexture(RegistrySupplier<Item> itemObject, String texturePath) {
        withExistingParent(itemObject.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/" + texturePath));
    }

    private void generatedItemIfTextureExists(RegistrySupplier<Item> item, String texturePath) {
        ResourceLocation texture = modLoc("textures/item/" + texturePath + ".png");
        if (!existingFileHelper.exists(texture, PackType.CLIENT_RESOURCES)) {
            return;
        }
        withExistingParent(item.getId().getPath(), "item/generated")
                .texture("layer0", modLoc("item/" + texturePath));
    }

    private boolean powderTextureExists(String baseName) {
        ResourceLocation texture = modLoc("textures/item/powders/powder_" + baseName + ".png");
        return existingFileHelper.exists(texture, PackType.CLIENT_RESOURCES);
    }

    private boolean powderTinyTextureExists(String baseName) {
        ResourceLocation texture = modLoc("textures/item/powders/tiny/powder_" + baseName + "_tiny.png");
        return existingFileHelper.exists(texture, PackType.CLIENT_RESOURCES);
    }

    private void trimmedArmorItem(RegistrySupplier<Item> itemRegistrySupplier) {
        final String MOD_ID = MainRegistry.MOD_ID;

        if(itemRegistrySupplier.get() instanceof ArmorItem armorItem) {
            trimMaterials.entrySet().forEach(entry -> {

                ResourceKey<TrimMaterial> trimMaterial = entry.getKey();
                float trimValue = entry.getValue();

                String armorType = switch (armorItem.getEquipmentSlot()) {
                    case HEAD -> "helmet";
                    case CHEST -> "chestplate";
                    case LEGS -> "leggings";
                    case FEET -> "boots";
                    default -> "";
                };

                String armorItemPath = "item/" + armorItem;
                String trimPath = "trims/items/" + armorType + "_trim_" + trimMaterial.location().getPath();
                String currentTrimName = armorItemPath + "_" + trimMaterial.location().getPath() + "_trim";
                                ResourceLocation armorItemResLoc = ResourceLocation.fromNamespaceAndPath(MOD_ID, armorItemPath);

                ResourceLocation trimResLoc = ResourceLocation.tryParse(trimPath); // minecraft namespace
                                ResourceLocation trimNameResLoc = ResourceLocation.fromNamespaceAndPath(MOD_ID, currentTrimName);


                existingFileHelper.trackGenerated(trimResLoc, PackType.CLIENT_RESOURCES, ".png", "textures");

                getBuilder(currentTrimName)
                        .parent(new ModelFile.UncheckedModelFile("item/generated"))
                        .texture("layer0", armorItemResLoc)
                        .texture("layer1", trimResLoc);

                this.withExistingParent(itemRegistrySupplier.getId().getPath(),
                                mcLoc("item/generated"))
                        .override()
                        .model(new ModelFile.UncheckedModelFile(trimNameResLoc))
                        .predicate(mcLoc("trim_type"), trimValue).end()
                        .texture("layer0",
                                                                ResourceLocation.fromNamespaceAndPath(MOD_ID,
                                        "item/" + itemRegistrySupplier.getId().getPath()));

            });
        }
    }

    public void evenSimplerBlockItem(RegistrySupplier<Block> block) {
        this.withExistingParent(MainRegistry.MOD_ID + ":" + BuiltInRegistries.BLOCK.getKey(block.get()).getPath(),
                modLoc("block/" + BuiltInRegistries.BLOCK.getKey(block.get()).getPath()));
    }

    /**
     * {@code hbm_m:missile_loader} item model — OBJ under {@code models/missiles/}, texture under {@code models/missile/}.
     * No {@code display} block: transforms come from {@link com.hbm_m.client.render.item.ItemRenderMissileGeneric}.
     */
    private void missileItemFromObjModel(String itemPath, MissileFormFactorModels hull, ResourceLocation texture) {
        objPartItemModel(itemPath, hull.getObjModel(), texture, hull.getPartNames().toArray(String[]::new));
    }

    /**
     * OBJ item model via {@code hbm_m:missile_loader}; texture under {@code textures/models/missile/} (block atlas).
     * BEWLR applies transforms — no {@code display} block (see missiles / range detonator).
     */
    private void objPartItemModel(String itemPath, ResourceLocation objModel, ResourceLocation texture, String... parts) {
        getBuilder(itemPath).customLoader((parent, helper) ->
                new CustomLoaderBuilder<ItemModelBuilder>(
                        ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "missile_loader"), parent, helper) {
                    @Override
                    public JsonObject toJson(JsonObject json) {
                        super.toJson(json);
                        json.addProperty("model", objModel.toString());
                        json.addProperty("flip_v", true);
                        JsonArray partsArray = new JsonArray();
                        for (String part : parts) {
                            partsArray.add(part);
                        }
                        json.add("parts", partsArray);
                        JsonObject textures = new JsonObject();
                        String tex = texture.toString();
                        textures.addProperty("default", tex);
                        textures.addProperty("particle", tex);
                        json.add("textures", textures);
                        return json;
                    }
                });
    }

    private void generateMissileItemModels() {
        for (MissileItemModelDefinitions.Definition definition : MissileItemModelDefinitions.all()) {
            missileItemFromObjModel(definition.itemPath(), definition.hull(), definition.texture());
        }
    }

    /**
     * Item-модели больших батарей-паков (бэкпорт оригинала battery_pack_*.json): одна OBJ-часть
     * (Battery/Capacitor) модели сокета с текстурой тира через {@code hbm_m:battery_pack_loader}.
     * Display-трансформы скопированы из оригинала — геометрия OBJ идентична.
     */
    private void generateBatteryPackModels() {
        for (RegistrySupplier<Item> pack : ModItems.BATTERY_PACKS) {
            com.hbm_m.item.fekal_electric.ItemBatteryPack item = (com.hbm_m.item.fekal_electric.ItemBatteryPack) pack.get();
            String tierTex = "hbm_m:block/machine/" + item.pack.texture;
            String part = item.pack.isCapacitor() ? "Capacitor" : "Battery";
            getBuilder(pack.getId().getPath())
                    .transforms()
                            .transform(net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)
                                    .rotation(-164.5f, 11.35f, 165.04f).translation(-1.574f, 2.807f, 1.284f).scale(0.1406f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                                    .rotation(-164.5f, 11.35f, 165.04f).translation(-0.4145f, 3.049f, 1.592f).scale(0.1406f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                                    .rotation(154.92f, -4.53f, 177.88f).translation(0.177f, 3.661f, 2.024f).scale(0.15f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND)
                                    .rotation(154.92f, -4.53f, 177.88f).translation(0.177f, 3.661f, 2.024f).scale(0.15f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.GUI)
                                    .rotation(30f, 225f, 0f).translation(0f, 0f, 0f).scale(0.3125f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.HEAD)
                                    .rotation(0f, -50f, 155f).translation(5.223f, -21.046f, 6.225f).scale(0.6f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.GROUND)
                                    .rotation(0f, 90f, 0f).translation(0f, -1f, 0f).scale(0.1875f)
                            .end()
                            .transform(net.minecraft.world.item.ItemDisplayContext.FIXED)
                                    .rotation(0f, -90f, 0f).translation(0f, 3.44f, 0.5f).scale(0.375f)
                            .end()
                    .end()
                    .guiLight(net.minecraft.client.renderer.block.model.BlockModel.GuiLight.SIDE)
                    .customLoader((parent, helper) ->
                            new CustomLoaderBuilder<ItemModelBuilder>(
                                    ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "battery_pack"), parent, helper) {
                                @Override
                                public JsonObject toJson(JsonObject json) {
                                    super.toJson(json);
                                    json.addProperty("model", "hbm_m:models/block/machines/machine_battery_socket.obj");
                                    json.addProperty("flip_v", true);
                                    json.addProperty("part", part);
                                    json.addProperty("texture", tierTex);
                                    // Стандартная карта текстур: гарантия прошивки спрайта тира
                                    // в блок-атлас (иначе в мире будет missing tex).
                                    JsonObject textures = new JsonObject();
                                    textures.addProperty("default", tierTex);
                                    textures.addProperty("particle", tierTex);
                                    json.add("textures", textures);
                                    return json;
                                }
                            });
        }
    }

    /** Item model overrides by {@code hbm_m:tier} (see {@link com.hbm_m.client.ClientSetup}). */
    private void registerRadAbsorberItemModels() {
        ItemModelBuilder builder = withExistingParent("rad_absorber", modLoc("block/rad_absorber_base"));
        for (BlockAbsorber.EnumAbsorberTier tier : BlockAbsorber.EnumAbsorberTier.values()) {
            if (tier == BlockAbsorber.EnumAbsorberTier.BASE) {
                continue;
            }
            builder = builder.override()
                    .model(new ModelFile.UncheckedModelFile(modLoc("block/rad_absorber_" + tier.getSerializedName())))
                    .predicate(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "tier"), tier.ordinal())
                    .end();
        }
    }


    /**
     * RBMK pellet models, reproducing {@code ItemRBMKPellet}'s multi-pass rendering: the base
     * texture plus one of five enrichment overlays, plus the xenon overlay for the poisoned
     * states. The original selected these by item damage; here the {@code hbm_m:pellet_state}
     * item property (bound in ClientSetup) picks the matching override model.
     */
    private void rbmkPelletModels() {
        ResourceLocation stateProperty = modLoc("pellet_state");

        for (RegistrySupplier<Item> supplier : java.util.List.of(
                ModItems.RBMK_PELLET_UEU, ModItems.RBMK_PELLET_MEU, ModItems.RBMK_PELLET_HEU233,
                ModItems.RBMK_PELLET_HEU235, ModItems.RBMK_PELLET_UZH, ModItems.RBMK_PELLET_THMEU,
                ModItems.RBMK_PELLET_LEP, ModItems.RBMK_PELLET_MEP, ModItems.RBMK_PELLET_HEP,
                ModItems.RBMK_PELLET_HEP241, ModItems.RBMK_PELLET_LEA, ModItems.RBMK_PELLET_MEA,
                ModItems.RBMK_PELLET_HEA241, ModItems.RBMK_PELLET_HEA242, ModItems.RBMK_PELLET_MEN,
                ModItems.RBMK_PELLET_HEN, ModItems.RBMK_PELLET_MOX, ModItems.RBMK_PELLET_LES,
                ModItems.RBMK_PELLET_MES, ModItems.RBMK_PELLET_HES, ModItems.RBMK_PELLET_LEAUS,
                ModItems.RBMK_PELLET_HEAUS, ModItems.RBMK_PELLET_PO210BE, ModItems.RBMK_PELLET_RA226BE,
                ModItems.RBMK_PELLET_PU238BE, ModItems.RBMK_PELLET_BALEFIRE_GOLD,
                ModItems.RBMK_PELLET_FLASHLEAD, ModItems.RBMK_PELLET_BALEFIRE,
                ModItems.RBMK_PELLET_ZFB_BISMUTH, ModItems.RBMK_PELLET_ZFB_PU241,
                ModItems.RBMK_PELLET_ZFB_AM_MIX, ModItems.RBMK_PELLET_DRX)) {

            String name = supplier.getId().getPath();
            int states = supplier.get() instanceof com.hbm_m.item.rbmk.RBMKPelletItem pellet
                    ? pellet.stateCount() : 10;

            ItemModelBuilder base = pelletStateModel(name, name, 0);
            for (int state = 1; state < states; state++) {
                String variant = name + "_" + state;
                pelletStateModel(variant, name, state);
                base.override()
                        .predicate(stateProperty, state)
                        .model(new ModelFile.UncheckedModelFile(modLoc("item/" + variant)))
                        .end();
            }
        }
    }

    private ItemModelBuilder pelletStateModel(String modelName, String textureName, int state) {
        ItemModelBuilder builder = withExistingParent(modelName, "item/generated")
                .texture("layer0", modLoc("item/" + textureName))
                .texture("layer1", modLoc("item/rbmk_pellet_overlay_e" + (state % 5)));
        if (state >= 5) builder.texture("layer2", modLoc("item/rbmk_pellet_overlay_xenon"));
        return builder;
    }

}
//?}

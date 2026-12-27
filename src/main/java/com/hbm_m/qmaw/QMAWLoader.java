package com.hbm_m.qmaw;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.inventory.recipes.LegacyStacks;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.lib.RefStrings;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * 1:1 {@code com.hbm.qmaw.QMAWLoader}: liest beim Ressourcen-Neuladen alle Handbuchdateien
 * {@code assets/<ns>/manual/**.json} sowie flache Uebersetzungsdateien
 * {@code assets/<ns>/qmaw_lang/*.json}.
 *
 * <p>Die "agonyEngine" des Originals (Mod-Jar, Entwicklungsordner, ZIP- und Ordner-Ressourcenpakete
 * einzeln zerlegen) entfaellt: der Ressourcenmanager von 1.20 liefert genau diese Quellen schon
 * zusammengefuehrt. Addons koennen ihren Namespace ueber {@link #registerNamespace(String)}
 * anmelden.</p>
 */
public class QMAWLoader implements ResourceManagerReloadListener {

    private static final Logger LOGGER = LogManager.getLogger("hbm_m");

    private static final Set<String> NAMESPACES = ConcurrentHashMap.newKeySet();
    static {
        NAMESPACES.add(RefStrings.MODID);
    }

    public static volatile Map<String, QuickManualAndWiki> qmaw = Map.of();
    public static volatile Map<Item, QuickManualAndWiki> triggers = Map.of();
    public static volatile Map<Fluid, QuickManualAndWiki> fluidTriggers = Map.of();
    public static volatile Map<String, QuickManualAndWiki> wildcardPrefixes = Map.of();
    public static volatile List<QuickManualAndWiki> sortedPages = List.of();
    public static volatile List<String> unresolvedTriggers = List.of();
    public static volatile int sourceFiles;
    public static volatile int indexedTriggers;

    public static final Comparator<QuickManualAndWiki> COMPARATOR =
            (o1, o2) -> o1.getTitle().compareTo(o2.getTitle());

    /** Registers an addon namespace whose {@code manual/**.json} and {@code qmaw_lang/*.json} are loaded. */
    public static void registerNamespace(String namespace) {
        if (namespace != null && !namespace.isBlank()) {
            NAMESPACES.add(namespace);
        }
    }

    /** Registers a legacy 1.7.10 item/block name alias for QMAW {@code icon}/{@code trigger} resolution. */
    public static void registerAlias(String legacyName, String... targetIds) {
        ALIAS.put(legacyName, targetIds);
    }

    /** Registers a 1.7.10 fluid meta ID mapping for {@code hbm:item.fluid_icon}. */
    public static void registerFluidId(int id, String fluidName) {
        FLUID_IDS.put(id, fluidName);
    }

    /** Resolves the QMAW entry triggered by the given stack, preserving fluid type and prefix fallbacks. */
    public static QuickManualAndWiki getTrigger(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() == ModItems.FLUID_IDENTIFIER.get()) {
            Fluid fluid = FluidIdentifierItem.getType(stack, true);
            return (fluid != null && fluid != Fluids.EMPTY) ? fluidTriggers.get(fluid) : null;
        }
        QuickManualAndWiki exact = triggers.get(stack.getItem());
        if (exact != null) return exact;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null) {
            String path = id.getPath();
            for (Entry<String, QuickManualAndWiki> entry : wildcardPrefixes.entrySet()) {
                if (path.startsWith(entry.getKey())) return entry.getValue();
            }
        }
        return null;
    }

    @Override
    public void onResourceManagerReload(ResourceManager resMan) {
        QMAWClient.clearHovered();
        // During early client startup (before registries are fully visible on some loaders),
        // defer indexing until the first client tick when the player is ready.
        if (Minecraft.getInstance().player != null) {
            init(resMan);
        } else {
            QMAWClient.markReloadPending();
        }
    }

    /** Searches the asset folder for QMAW format JSON files and atomically publishes the index. */
    public static void init(ResourceManager resMan) {
        long timestamp = System.currentTimeMillis();
        LOGGER.info("[QMAW] Reloading manual...");

        Map<String, QuickManualAndWiki> pages = new LinkedHashMap<>();
        Map<Item, QuickManualAndWiki> itemTriggers = new HashMap<>();
        Map<Fluid, QuickManualAndWiki> fluidMap = new HashMap<>();
        Map<String, QuickManualAndWiki> prefixes = new LinkedHashMap<>();
        List<String> unresolved = new ArrayList<>();
        int[] stats = new int[2]; // [files, indexedTriggers]

        Map<String, Map<String, String>> langTables = loadLangTables(resMan);

        List<Entry<ResourceLocation, Resource>> found = new ArrayList<>(
                resMan.listResources("manual", rl -> rl.getPath().endsWith(".json")).entrySet());
        found.sort(Comparator.comparing(e -> e.getKey().toString()));

        for (Entry<ResourceLocation, Resource> entry : found) {
            ResourceLocation rl = entry.getKey();
            if (!NAMESPACES.contains(rl.getNamespace())) continue;
            stats[0]++;
            String name = rl.getPath().substring("manual/".length());
            try (Reader reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
                JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
                registerJsonInternal(name, obj, langTables, pages, itemTriggers, fluidMap, prefixes, unresolved, stats);
                logFoundManual(name);
            } catch (Exception ex) {
                LOGGER.info("[QMAW] Error reading manual " + name + ": " + ex);
            }
        }

        List<QuickManualAndWiki> sorted = new ArrayList<>();
        for (QuickManualAndWiki page : pages.values()) {
            if (!page.noIndex) sorted.add(page);
        }
        sorted.sort(COMPARATOR);

        qmaw = Map.copyOf(pages);
        triggers = Map.copyOf(itemTriggers);
        fluidTriggers = Map.copyOf(fluidMap);
        wildcardPrefixes = Map.copyOf(prefixes);
        sortedPages = List.copyOf(sorted);
        unresolvedTriggers = List.copyOf(unresolved);
        sourceFiles = stats[0];
        indexedTriggers = stats[1];

        LOGGER.info("[QMAW] Loaded " + pages.size() + "/" + stats[0] + " manual entries, "
                + stats[1] + " triggers (" + prefixes.size() + " prefix, " + unresolved.size()
                + " unresolved) in " + (System.currentTimeMillis() - timestamp) + "ms");
    }

    private static Map<String, Map<String, String>> loadLangTables(ResourceManager resMan) {
        Map<String, Map<String, String>> tables = new HashMap<>();
        List<Entry<ResourceLocation, Resource>> found = new ArrayList<>(
                resMan.listResources("qmaw_lang", rl -> rl.getPath().endsWith(".json")).entrySet());
        found.sort(Comparator.comparing(e -> e.getKey().toString()));
        for (Entry<ResourceLocation, Resource> entry : found) {
            ResourceLocation rl = entry.getKey();
            if (!NAMESPACES.contains(rl.getNamespace())) continue;
            String path = rl.getPath();
            String fileName = path.substring(path.lastIndexOf('/') + 1);
            String lang = fileName.substring(0, fileName.length() - 5).toLowerCase(Locale.ROOT);
            try (Reader reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
                JsonObject obj = JsonParser.parseReader(reader).getAsJsonObject();
                Map<String, String> map = tables.computeIfAbsent(lang, k -> new HashMap<>());
                for (Entry<String, JsonElement> kv : obj.entrySet()) {
                    if (kv.getValue().isJsonPrimitive()) {
                        map.put(kv.getKey(), kv.getValue().getAsString());
                    }
                }
            } catch (Exception ex) {
                LOGGER.info("[QMAW] Error reading qmaw_lang " + rl + ": " + ex);
            }
        }
        return tables;
    }

    public static void logFoundManual(String name) { LOGGER.debug("[QMAW] Found manual " + name); }

    /** Original {@code GunFactory.EnumAmmo} in Ordinalreihenfolge (Meta von {@code ammo_standard}). */
    private static final String[] AMMO = { "stone", "stone_ap", "stone_iron", "stone_shot", "m357_bp", "m357_sp", "m357_fmj", "m357_jhp", "m357_ap", "m357_express", "m44_bp", "m44_sp", "m44_fmj", "m44_jhp", "m44_ap", "m44_express", "p22_sp", "p22_fmj", "p22_jhp", "p22_ap", "p9_sp", "p9_fmj", "p9_jhp", "p9_ap", "r556_sp", "r556_fmj", "r556_jhp", "r556_ap", "r762_sp", "r762_fmj", "r762_jhp", "r762_ap", "r762_du", "bmg50_sp", "bmg50_fmj", "bmg50_jhp", "bmg50_ap", "bmg50_du", "b75", "b75_inc", "b75_exp", "g12_bp", "g12_bp_magnum", "g12_bp_slug", "g12", "g12_slug", "g12_flechette", "g12_magnum", "g12_explosive", "g12_phosphorus", "g26_flare", "g26_flare_supply", "g26_flare_weapon", "g40_he", "g40_heat", "g40_demo", "g40_inc", "g40_phosphorus", "rocket_he", "rocket_heat", "rocket_demo", "rocket_inc", "rocket_phosphorus", "flame_diesel", "flame_gas", "flame_napalm", "flame_balefire", "capacitor", "capacitor_overcharge", "capacitor_ir", "tau_uranium", "coil_tungsten", "coil_ferrouranium", "nuke_standard", "nuke_demo", "nuke_high", "nuke_tots", "nuke_hive", "g10", "g10_shrapnel", "g10_du", "g10_slug", "r762_he", "bmg50_he", "g10_explosive", "p45_sp", "p45_fmj", "p45_jhp", "p45_ap", "p45_du", "ct_hook", "ct_mortar", "ct_mortar_charge", "nuke_balefire", "bmg50_sm" };
    /** Original {@code ItemSatellite.EnumSatType}. */
    private static final String[] SATELLITE = { "spy", "scanner", "radar", "miner_astro", "miner_lunar", "precision_laser", "death_ray", "xenium_resonator", "relay", "detector", "ray_scan" };
    /** Fluessigkeits-IDs des Originals, die in den Handbuchdateien vorkommen ({@code fluid_icon}-Meta). */
    private static final Map<Integer, String> FLUID_IDS = new HashMap<>();
    static {
        FLUID_IDS.put(1, "WATER");
        FLUID_IDS.put(2, "STEAM");
        FLUID_IDS.put(3, "HOTSTEAM");
        FLUID_IDS.put(4, "SUPERHOTSTEAM");
        FLUID_IDS.put(5, "ULTRAHOTSTEAM");
        FLUID_IDS.put(8, "DEUTERIUM");
        FLUID_IDS.put(9, "TRITIUM");
        FLUID_IDS.put(10, "CRUDE_OIL");
        FLUID_IDS.put(11, "HOTOIL");
        FLUID_IDS.put(12, "HEAVYOIL");
        FLUID_IDS.put(13, "BITUMEN");
        FLUID_IDS.put(14, "SMEAR");
        FLUID_IDS.put(15, "HEATINGOIL");
        FLUID_IDS.put(16, "RECLAIMED");
        FLUID_IDS.put(17, "PETROIL");
        FLUID_IDS.put(18, "LUBRICANT");
        FLUID_IDS.put(19, "NAPHTHA");
        FLUID_IDS.put(20, "DIESEL");
        FLUID_IDS.put(21, "LIGHTOIL");
        FLUID_IDS.put(22, "KEROSENE");
        FLUID_IDS.put(23, "GAS");
        FLUID_IDS.put(24, "PETROLEUM");
        FLUID_IDS.put(25, "LPG");
        FLUID_IDS.put(26, "BIOGAS");
        FLUID_IDS.put(27, "BIOFUEL");
        FLUID_IDS.put(28, "NITAN");
        FLUID_IDS.put(33, "AMAT");
        FLUID_IDS.put(35, "PEROXIDE");
        FLUID_IDS.put(38, "HYDROGEN");
        FLUID_IDS.put(40, "XENON");
        FLUID_IDS.put(42, "MERCURY");
        FLUID_IDS.put(46, "GASOLINE");
        FLUID_IDS.put(47, "COALGAS");
        FLUID_IDS.put(48, "SPENTSTEAM");
        FLUID_IDS.put(55, "CARBONDIOXIDE");
        FLUID_IDS.put(58, "DEATH");
        FLUID_IDS.put(60, "HEAVYWATER");
        FLUID_IDS.put(61, "CRACKOIL");
        FLUID_IDS.put(62, "COALOIL");
        FLUID_IDS.put(63, "HOTCRACKOIL");
        FLUID_IDS.put(64, "NAPHTHA_CRACK");
        FLUID_IDS.put(65, "LIGHTOIL_CRACK");
        FLUID_IDS.put(66, "DIESEL_CRACK");
        FLUID_IDS.put(67, "AROMATICS");
        FLUID_IDS.put(68, "UNSATURATEDS");
        FLUID_IDS.put(72, "PETROIL_LEADED");
        FLUID_IDS.put(73, "GASOLINE_LEADED");
        FLUID_IDS.put(74, "COALGAS_LEADED");
        FLUID_IDS.put(75, "SULFURIC_ACID");
        FLUID_IDS.put(79, "WOODOIL");
        FLUID_IDS.put(80, "COALCREOSOTE");
        FLUID_IDS.put(82, "NITRIC_ACID");
        FLUID_IDS.put(83, "SOLVENT");
        FLUID_IDS.put(84, "BLOOD");
        FLUID_IDS.put(85, "BLOOD_HOT");
        FLUID_IDS.put(87, "OXYHYDROGEN");
        FLUID_IDS.put(88, "RADIOSOLVENT");
        FLUID_IDS.put(89, "CHLORINE");
        FLUID_IDS.put(90, "HEAVYOIL_VACUUM");
        FLUID_IDS.put(91, "REFORMATE");
        FLUID_IDS.put(92, "LIGHTOIL_VACUUM");
        FLUID_IDS.put(93, "SOURGAS");
        FLUID_IDS.put(94, "XYLENE");
        FLUID_IDS.put(95, "HEATINGOIL_VACUUM");
        FLUID_IDS.put(96, "DIESEL_REFORM");
        FLUID_IDS.put(97, "DIESEL_CRACK_REFORM");
        FLUID_IDS.put(98, "KEROSENE_REFORM");
        FLUID_IDS.put(99, "REFORMGAS");
        FLUID_IDS.put(102, "MUSTARDGAS");
        FLUID_IDS.put(104, "OIL_COKER");
        FLUID_IDS.put(105, "NAPHTHA_COKER");
        FLUID_IDS.put(106, "GAS_COKER");
        FLUID_IDS.put(107, "EGG");
        FLUID_IDS.put(108, "CHOLESTEROL");
        FLUID_IDS.put(110, "FISHOIL");
        FLUID_IDS.put(111, "SUNFLOWEROIL");
        FLUID_IDS.put(112, "NITROGLYCERIN");
        FLUID_IDS.put(114, "CHLOROCALCITE_SOLUTION");
        FLUID_IDS.put(115, "CHLOROCALCITE_MIX");
        FLUID_IDS.put(116, "CHLOROCALCITE_CLEANED");
        FLUID_IDS.put(117, "POTASSIUM_CHLORIDE");
        FLUID_IDS.put(118, "CALCIUM_CHLORIDE");
        FLUID_IDS.put(119, "CALCIUM_SOLUTION");
        FLUID_IDS.put(124, "HEAVYWATER_HOT");
        FLUID_IDS.put(133, "OIL_DS");
        FLUID_IDS.put(134, "HOTOIL_DS");
        FLUID_IDS.put(135, "CRACKOIL_DS");
        FLUID_IDS.put(136, "HOTCRACKOIL_DS");
        FLUID_IDS.put(137, "NAPHTHA_DS");
        FLUID_IDS.put(138, "LIGHTOIL_DS");
    }

    /**
     * Umbenennungen 1.7.10 -> Port fuer die Handbuchdateien ({@code name} oder {@code name#meta}); was
     * hier fehlt, loest {@link LegacyStacks#item} ueber die Wortreihenfolge auf. Ein Platzhalter-Meta
     * (32767) steht fuer alle Varianten und kann deshalb mehrere Gegenstaende liefern.
     */
    private static final Map<String, String[]> ALIAS = new HashMap<>();
    private static void alias(String from, String... to) { ALIAS.put(from, to); }
    static {
        alias("hbm:item.chunk_ore#0", "rareground_ore_chunk");
        alias("hbm:item.missile_anti_ballistic", "missile_anti_ballistic");
        alias("hbm:item.coke#0", "coal_coke");
        alias("hbm:item.coke#32767", "coal_coke", "lignite_coke", "coke_petroleum");
        alias("hbm:item.ingot_copper", "minecraft:copper_ingot");
        alias("hbm:item.powder_aluminium", "aluminum_powder");
        alias("hbm:item.powder_borax", "borax");
        alias("hbm:item.pa_coil#0", "pa_coil_gold");
        alias("hbm:item.pa_coil#32767", "pa_coil_gold", "pa_coil_niobium", "pa_coil_bscco", "pa_coil_chlorophyte");
        alias("hbm:tile.furnace_combination", "combination_oven");
        alias("hbm:tile.fusion_collector", "collector");
        alias("hbm:tile.fusion_coupler", "coupler");
        alias("hbm:tile.fusion_klystron", "klystron");
        alias("hbm:tile.fusion_mhdt", "mhdt");
        alias("hbm:tile.fusion_torus", "torus");
        alias("hbm:tile.heater_oven", "heating_oven");
        alias("hbm:tile.machine_assembly_machine", "advanced_assembly_machine");
        alias("hbm:tile.machine_catalytic_cracker", "cracking_tower");
        alias("hbm:tile.machine_condenser", "steam_condenser");
        alias("hbm:tile.machine_diesel", "dieselgen");
        alias("hbm:tile.machine_fracking_tower", "hydraulic_frackining_tower");
        alias("hbm:tile.machine_tower_large", "cooling_tower");
        alias("hbm:tile.machine_well", "derrick");
        alias("hbm:tile.pa_beamline", "beamline");
        alias("hbm:tile.pa_dipole", "dipole");
        alias("hbm:tile.pa_quadrupole", "quadrupole");
        alias("hbm:tile.pa_rfc", "rfc");
        alias("hbm:tile.pile_device#0", "pile_loader");
        alias("hbm:tile.pile_device#1", "pile_vent");
        alias("hbm:tile.pile_device#2", "pile_control");
        alias("hbm:tile.rbmk_rod", "rbmk_element");
        alias("hbm:tile.rbmk_rod_mod", "rbmk_element_mod");
        for (int i = 0; i < AMMO.length; i++) alias("hbm:item.ammo_standard#" + i, "ammo_standard_" + AMMO[i]);
        for (int i = 0; i < SATELLITE.length; i++) alias("hbm:item.satellite#" + i, "satellite_" + SATELLITE[i]);
    }

    private static String wildcardPrefix(JsonArray array) {
        if (array.size() < 3 || !array.get(2).isJsonPrimitive() || array.get(2).getAsInt() != 32767) return null;
        String id = array.get(0).getAsString();
        if (id.equals("hbm:item.coke") || id.equals("hbm:coke")) return "coke_";
        if (id.equals("hbm:item.wire_dense") || id.equals("hbm:wire_dense")) return "wire_dense_";
        return null;
    }

    private static Item byId(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.contains(":") ? id : RefStrings.MODID + ":" + id);
        if (rl == null) return Items.AIR;
        return BuiltInRegistries.ITEM.get(rl);
    }

    /**
     * Original {@code SerializableRecipe.readItemStack}: {@code [name, (count, (meta))]}; mehrere
     * Treffer nur bei Platzhalter-Meta. Fuer {@code hbm:item.fluid_icon} wird als drittes Element
     * sowohl die numerische 1.7.10-ID als auch ein direkter Fluessigkeitsname akzeptiert.
     */
    public static List<ItemStack> readItemStacks(JsonArray array) {
        List<ItemStack> out = new ArrayList<>();
        String name = array.get(0).getAsString();
        int count = array.size() > 1 ? array.get(1).getAsInt() : 1;
        JsonElement third = array.size() > 2 ? array.get(2) : null;
        String fluidName = (third != null && third.isJsonPrimitive() && third.getAsJsonPrimitive().isString())
                ? third.getAsString() : null;
        int meta = (third == null || fluidName != null) ? 0 : third.getAsInt();

        // fluid_icon: im Port der Fluessigkeitskennzeichner mit gesetzter Fluessigkeit
        if (name.equals("hbm:item.fluid_icon")) {
            String fluid = fluidName != null ? fluidName : FLUID_IDS.get(meta);
            Fluid f = fluid != null ? LegacyStacks.fluid(fluid) : null;
            if (f != null && f != Fluids.EMPTY) {
                ItemStack stack = new ItemStack(ModItems.FLUID_IDENTIFIER.get(), count);
                FluidIdentifierItem.setType(stack, f, true);
                out.add(stack);
            }
            return out;
        }

        String[] alias = ALIAS.get(name + "#" + meta);
        if (alias == null) alias = ALIAS.get(name);
        if (alias != null) {
            for (String id : alias) {
                Item item = byId(id);
                if (item != Items.AIR) out.add(new ItemStack(item, count));
            }
            return out;
        }

        Item item = LegacyStacks.item(name);
        if (item == Items.AIR) {
            // Port laesst die Praefixe machine_/heater_/furnace_ meist weg
            String path = name.substring(name.indexOf(':') + 1);
            if (path.startsWith("item.") || path.startsWith("tile.")) path = path.substring(5);
            for (String pre : new String[] { "machine_", "heater_", "furnace_" }) {
                if (path.startsWith(pre)) {
                    item = LegacyStacks.item("hbm:" + path.substring(pre.length()));
                    if (item != Items.AIR) break;
                }
            }
        }
        if (item != Items.AIR) out.add(new ItemStack(item, count));
        return out;
    }

    public static ItemStack readItemStack(JsonArray array) {
        List<ItemStack> stacks = readItemStacks(array);
        return stacks.isEmpty() ? null : stacks.get(0);
    }

    /** Backwards-compatible overload that inserts directly into the published snapshots. */
    public static void registerJson(String file, JsonObject json) {
        registerJson(file, json, Map.of());
    }

    /** Backwards-compatible overload without external {@code qmaw_lang} tables. */
    public static void registerJson(String file, JsonObject json, Map<String, Map<String, String>> langTables) {
        Map<String, QuickManualAndWiki> pages = new LinkedHashMap<>(qmaw);
        Map<Item, QuickManualAndWiki> itemTriggers = new HashMap<>(triggers);
        Map<Fluid, QuickManualAndWiki> fluidMap = new HashMap<>(fluidTriggers);
        Map<String, QuickManualAndWiki> prefixes = new LinkedHashMap<>(wildcardPrefixes);
        List<String> unresolved = new ArrayList<>(unresolvedTriggers);
        int[] stats = new int[] { sourceFiles, indexedTriggers };

        registerJsonInternal(file, json, langTables, pages, itemTriggers, fluidMap, prefixes, unresolved, stats);

        List<QuickManualAndWiki> sorted = new ArrayList<>();
        for (QuickManualAndWiki page : pages.values()) {
            if (!page.noIndex) sorted.add(page);
        }
        sorted.sort(COMPARATOR);

        qmaw = Map.copyOf(pages);
        triggers = Map.copyOf(itemTriggers);
        fluidTriggers = Map.copyOf(fluidMap);
        wildcardPrefixes = Map.copyOf(prefixes);
        sortedPages = List.copyOf(sorted);
        unresolvedTriggers = List.copyOf(unresolved);
        indexedTriggers = stats[1];
    }

    private static void registerJsonInternal(
            String file,
            JsonObject json,
            Map<String, Map<String, String>> langTables,
            Map<String, QuickManualAndWiki> pages,
            Map<Item, QuickManualAndWiki> itemTriggers,
            Map<Fluid, QuickManualAndWiki> fluidMap,
            Map<String, QuickManualAndWiki> prefixes,
            List<String> unresolved,
            int[] stats) {

        String name = json.get("name").getAsString();

        if (pages.containsKey(name)) {
            LOGGER.info("[QMAW] Overriding existing entry " + file);
        }

        QuickManualAndWiki qmawEntry = new QuickManualAndWiki(name);

        if (json.has("icon")) {
            qmawEntry.setIcon(readItemStack(json.get("icon").getAsJsonArray()));
        }

        // Inline title/content (kept for resource-pack backwards compatibility)
        if (json.has("title") && json.get("title").isJsonObject()) {
            JsonObject title = json.get("title").getAsJsonObject();
            for (Entry<String, JsonElement> part : title.entrySet()) {
                qmawEntry.addTitle(part.getKey(), part.getValue().getAsString());
            }
        }
        if (json.has("content") && json.get("content").isJsonObject()) {
            JsonObject content = json.get("content").getAsJsonObject();
            for (Entry<String, JsonElement> part : content.entrySet()) {
                qmawEntry.addLang(part.getKey(), part.getValue().getAsString());
            }
        }

        // Flat qmaw_lang/*.json entries override inline values
        String keyPrefix = json.has("lang_key")
                ? json.get("lang_key").getAsString()
                : "qmaw." + file.substring(0, file.length() - 5).replace('/', '.');
        String titleKey = keyPrefix + ".title";
        String contentKey = keyPrefix + ".content";
        for (Entry<String, Map<String, String>> langEntry : langTables.entrySet()) {
            String lang = langEntry.getKey();
            Map<String, String> map = langEntry.getValue();
            if (map.containsKey(titleKey)) qmawEntry.addTitle(lang, map.get(titleKey));
            if (map.containsKey(contentKey)) qmawEntry.addLang(lang, map.get(contentKey));
        }

        if (json.has("trigger") && json.get("trigger").isJsonArray()) {
            JsonArray triggerArray = json.get("trigger").getAsJsonArray();
            for (JsonElement element : triggerArray) {
                JsonArray arr = element.getAsJsonArray();
                String prefix = wildcardPrefix(arr);
                if (prefix != null) {
                    prefixes.put(prefix, qmawEntry);
                    stats[1]++;
                    continue;
                }
                List<ItemStack> trigger = readItemStacks(arr);
                // items get renamed and removed all the time, so we add some more debug goodness for those cases
                if (trigger.isEmpty()) {
                    String problem = file + " -> " + element;
                    unresolved.add(problem);
                    LOGGER.debug("[QMAW] Manual " + file + " references nonexistent trigger " + element);
                } else {
                    for (ItemStack t : trigger) {
                        stats[1]++;
                        if (t.getItem() == ModItems.FLUID_IDENTIFIER.get()) {
                            Fluid fluid = FluidIdentifierItem.getType(t, true);
                            if (fluid != null && fluid != Fluids.EMPTY) {
                                fluidMap.put(fluid, qmawEntry);
                            }
                        } else {
                            itemTriggers.put(t.getItem(), qmawEntry);
                        }
                    }
                }
            }
        }

        if (json.has("noindex") && json.get("noindex").getAsBoolean()) {
            qmawEntry.noIndex();
        }

        if (!qmawEntry.contents.isEmpty()) {
            pages.put(name, qmawEntry);
        }
    }
}

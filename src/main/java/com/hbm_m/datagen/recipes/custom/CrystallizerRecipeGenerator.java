package com.hbm_m.datagen.recipes.custom;
//? if forge {
import com.hbm_m.block.ModBlocks;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;

import dev.architectury.fluid.FluidStack;
import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Consumer;

/**
 * Генератор JSON-рецептов рудного окислителя ({@code hbm_m:crystallizer}).
 *
 * <p>Порт раскомментированных рецептов из удалённого статического {@code CrystallizerRecipes.registerDefaults()}.
 * TODO-рецепты (предметы/блоки, ещё не портированные в мод) намеренно пропущены — раскомментировать
 * и поправить ссылки, когда соответствующий предмет появится. Рецепты bedrock-ore ( addItemAny / addItem
 * с slop1000@64) также не перенесены за ненадобностью для data-driven flows.</p>
 *
 * <p>Чистый ванильный 1.20.1 код внутри {@code //? if forge} — датаген только для 1.20.1-forge.
 * Жидкостные «кислоты» создаются через {@link FluidStack#create} из {@link ModFluids} (mB).</p>
 *
 * <p><b>Соответствие оригиналу:</b></p>
 * <ul>
 *   <li>{@code BASE_TIME=600} — большинство рудных рецептов (addOreTag по умолчанию).</li>
 *   <li>{@code UTILITY_TIME=100} — лёгкая обработка (ROTTEN_FLESH→LEATHER, COBBLESTONE→REINFORCED_STONE).</li>
   *   <li>{@code MIXING_TIME=20} — смешивание (BONE→16 SLIME; «dye meta 15» = костная мука → 4 SLIME
   *       живёт в OrigMachineRecipeGenerator как slime_ball_1).</li>
 *   <li>{@code peroxide=PEROXIDE@500}, {@code sulfur=SULFURIC_ACID@500}.</li>
 *   <li>{@code productivity=0.05} для всех рудных, 0.25 — для ROTTEN_FLESH→LEATHER.</li>
 * </ul>
 */
public final class CrystallizerRecipeGenerator {

    // Длительности (прямые порты констант из CrystallizerRecipes).
    private static final int BASE_TIME    = 600;  // 30 сек — большинство рудных рецептов
    private static final int UTILITY_TIME = 100;  //  5 сек — лёгкая обработка / превращения
    private static final int MIXING_TIME  = 20;   //  1 сек — смешивания

    // Жидкости по умолчанию (прямые порты из CrystallizerRecipes.registerDefaults).
    private static final FluidStack PEROXIDE = fluid(ModFluids.PEROXIDE,       500);
    private static final FluidStack SULFUR   = fluid(ModFluids.SULFURIC_ACID, 500);

    private CrystallizerRecipeGenerator() {}

    public static void generate(Consumer<FinishedRecipe> writer) {
        bedrockChain(writer);
        // ═══════════════════════════════════════════════════════════════════
        // БАЗОВЫЕ РУДЫ (перекись водорода 500 mB, baseTime, prod 0.05)
        // ═══════════════════════════════════════════════════════════════════
        ore(writer, "coal",        "forge:ores/coal",       ModMaterialItems.item(ModMaterials.COAL, MaterialShape.CRYSTAL));
        ore(writer, "iron",        "forge:ores/iron",       ModMaterialItems.item(ModMaterials.IRON, MaterialShape.CRYSTAL));
        ore(writer, "gold",        "forge:ores/gold",       ModMaterialItems.item(ModMaterials.GOLD, MaterialShape.CRYSTAL));
        ore(writer, "redstone",    "forge:ores/redstone",   ModMaterialItems.item(ModMaterials.REDSTONE, MaterialShape.CRYSTAL));
        ore(writer, "lapis",       "forge:ores/lapis",      ModMaterialItems.item(ModMaterials.LAPIS, MaterialShape.CRYSTAL));
        ore(writer, "diamond",     "forge:ores/diamond",    ModMaterialItems.item(ModMaterials.DIAMOND, MaterialShape.CRYSTAL));
        ore(writer, "copper",      "hbm_m:oredict/ore/copper",     ModMaterialItems.item(ModMaterials.COPPER, MaterialShape.CRYSTAL));
        ore(writer, "sulfur",      "forge:ores/sulfur",     ModMaterialItems.item(ModMaterials.SULFUR, MaterialShape.CRYSTAL));
        // Оригинал: OreDictStack(KNO.ore()) -> crystal_niter (CrystallizerRecipes:72). Порт-ключ оригинала —
        // hbm_m:oredict/ore/saltpeter (содержит hbm_m:niter_ore); forge:ores/niter не существует.
        ore(writer, "niter",       "hbm_m:oredict/ore/saltpeter", ModMaterialItems.item(ModMaterials.NITER, MaterialShape.CRYSTAL));
        ore(writer, "aluminum",    "forge:ores/aluminum",   ModMaterialItems.item(ModMaterials.ALUMINIUM, MaterialShape.CRYSTAL));
        ore(writer, "fluorite",    "forge:ores/fluorite",   ModMaterialItems.item(ModMaterials.FLUORITE, MaterialShape.CRYSTAL));
        ore(writer, "beryllium",   "forge:ores/beryllium",  ModMaterialItems.item(ModMaterials.BERYLLIUM, MaterialShape.CRYSTAL));
        ore(writer, "lead",        "forge:ores/lead",       ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.CRYSTAL));
        ore(writer, "cinnabar",    "forge:ores/cinnabar",   ModMaterialItems.item(ModMaterials.CINNEBAR, MaterialShape.CRYSTAL));

        // ═══════════════════════════════════════════════════════════════════
        // РАДИОАКТИВНЫЕ / ТУГОПЛАВКИЕ РУДЫ (серная кислота 500 mB, baseTime, prod 0.05)
        // ═══════════════════════════════════════════════════════════════════
        ore(writer, "uranium",     "forge:ores/uranium",     ModMaterialItems.item(ModMaterials.URANIUM, MaterialShape.CRYSTAL),     SULFUR);
        ore(writer, "thorium",     "forge:ores/thorium",     ModMaterialItems.item(ModMaterials.THORIUM, MaterialShape.CRYSTAL),     SULFUR);
        // Оригинал: OreDictStack(PU.ore()) (CrystallizerRecipes:69). Порт-ключ — hbm_m:oredict/ore/plutonium
        // (содержит hbm_m:ore_nether_plutonium); forge:ores/plutonium не существует.
        ore(writer, "plutonium",   "hbm_m:oredict/ore/plutonium", ModMaterialItems.item(ModMaterials.PLUTONIUM, MaterialShape.CRYSTAL),   SULFUR);
        ore(writer, "titanium",    "forge:ores/titanium",    ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.CRYSTAL),     SULFUR);
        ore(writer, "tungsten",    "forge:ores/tungsten",    ModMaterialItems.item(ModMaterials.TUNGSTEN, MaterialShape.CRYSTAL),     SULFUR);
        // Оригинал: OreDictStack(LI.ore() = {ore_gneiss_lithium}) и CO.ore() = {ore_cobalt, ore_nether_cobalt}
        // (CrystallizerRecipes:80/81). Теги forge:ores/lithium и forge:ores/cobalt заполняются
        // статическими файлами src/main/resources/data/forge/tags/items/ores/{lithium,cobalt}.json
        // (порт-руды: lithium_ore + lithium_ore_deepslate + gneiss_lithium_ore; cobalt_ore +
        // cobalt_ore_deepslate + nether_cobalt_ore) — как уже сделано для lead/sulfur/coal и др.
        ore(writer, "lithium",     "forge:ores/lithium",     ModMaterialItems.item(ModMaterials.LITHIUM, MaterialShape.CRYSTAL),     SULFUR);
        ore(writer, "cobalt",      "forge:ores/cobalt",      ModMaterialItems.item(ModMaterials.COBALT, MaterialShape.CRYSTAL),      SULFUR);
        ore(writer, "schrabidium", "forge:ores/schrabidium", ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.CRYSTAL), SULFUR);

        // Редкоземельные руды — серная. Оригинал: OreDictStack("oreRareEarth") (CrystallizerRecipes:86),
        // порт-ключ — hbm_m:oredict/ore/rare_earth = {hbm_m:ore_rare, hbm_m:gneiss_rare_ore}.
        // (crystal_rare_1 в OrigMachineRecipeGenerator удалён как дубликат этого рецепта.)
        ore(writer, "rare_earth", "hbm_m:oredict/ore/rare_earth", ModMaterialItems.item(ModMaterials.RARE, MaterialShape.CRYSTAL), SULFUR);

        // ═══════════════════════════════════════════════════════════════════
        // УТИЛИТАРНЫЕ ПРЕОБРАЗОВАНИЯ
        // ═══════════════════════════════════════════════════════════════════
        // Гнилое мясо → кожа (utilityTime, prod 0.25, перекись).
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        Items.ROTTEN_FLESH, 1, PEROXIDE,
                        new ItemStack(Items.LEATHER), UTILITY_TIME, 0.25f)
                .save(writer, "crystallizer/rotten_flesh_to_leather");

        // Булыжник → укреплённый камень (utilityTime, перекись).
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        Items.COBBLESTONE, 1, PEROXIDE,
                        new ItemStack(ModBlocks.REINFORCED_STONE.get()), UTILITY_TIME, 0f)
                .save(writer, "crystallizer/cobblestone_to_reinforced_stone");

        // Кость → 16 слизи (mixing, серная 1000 mB).
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        Items.BONE, 1, fluid(ModFluids.SULFURIC_ACID, 1_000),
                        new ItemStack(Items.SLIME_BALL, 16), MIXING_TIME, 0f)
                .save(writer, "crystallizer/bone_to_slime");

        // (Рецепт «краситель → 4 слизи» — в OrigMachineRecipeGenerator как slime_ball_1:
        //  оригинал CrystallizerRecipes:106 брал dye meta 15 = КОСТНУЮ МУКУ (minecraft:bone_meal),
        //  а не чёрный краситель.)

        // Смолы (GIT CrystallizerRecipes: три вида смолы уходят в воск хлором, воск и парафин
        // дают заряженную гранулу и красную таблетку). Замыкает ветку нефтехимии: рафинёр
        // теперь выдаёт смолу побочным продуктом.
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        ModItems.OIL_TAR_CRUDE.get(), 1, fluid(ModFluids.CHLORINE, 250),
                        new ItemStack(ModItems.OIL_TAR_WAX.get()), 20, 0f)
                .save(writer, "crystallizer/tar_crude_to_wax");
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        ModItems.OIL_TAR_CRACK.get(), 1, fluid(ModFluids.CHLORINE, 100),
                        new ItemStack(ModItems.OIL_TAR_WAX.get()), 20, 0f)
                .save(writer, "crystallizer/tar_crack_to_wax");
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        ModItems.OIL_TAR_PARAFFIN.get(), 1, fluid(ModFluids.CHLORINE, 100),
                        new ItemStack(ModItems.OIL_TAR_WAX.get()), 20, 0f)
                .save(writer, "crystallizer/tar_paraffin_to_wax");
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        ModItems.OIL_TAR_WAX.get(), 1, fluid(ModFluids.IONGEL, 500),
                        new ItemStack(ModItems.PELLET_CHARGED.get()), 200, 0f)
                .save(writer, "crystallizer/tar_wax_to_pellet_charged");
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        ModItems.OIL_TAR_PARAFFIN.get(), 1, fluid(ModFluids.ESTRADIOL, 250),
                        new ItemStack(ModItems.PILL_RED.get()), 200, 0f)
                .save(writer, "crystallizer/tar_paraffin_to_pill_red");

        // Bewehrung + 1000 mB Beton -> Bewehrter Beton (Zeit 1 wie im Original).

        // Bewehrung + 1000 mB Beton -> Bewehrter Beton (Zeit 1 wie im Original).
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        ModBlocks.REBAR.get().asItem(), 1, fluid(ModFluids.CONCRETE, 1_000),
                        new ItemStack(ModBlocks.CONCRETE_REBAR.get()), 1, 0f)
                .save(writer, "crystallizer/rebar_to_concrete_rebar");

        // Original: for(i < ScrapType.values().length) scrap_plastic@i -> circuit_star_piece@i (baseTime, Perhydrol)
        for (String type : ModItems.SCRAP_PLASTIC_TYPES) {
            CrystallizerRecipeBuilder.crystallizerRecipe(
                            ModItems.scrapPlastic(type), 1, PEROXIDE,
                            new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hbm_m", "circuit_star_piece_" + type))),
                            BASE_TIME, 0f)
                    .save(writer, "crystallizer/scrap_plastic_to_circuit_star_piece_" + type);
        }
    }

    /** Руда по forge-тегу с перекисью 500 mB, baseTime, productivity 0.05 (базовый случай). */
    private static void ore(Consumer<FinishedRecipe> writer, String name, String tagId,
                            net.minecraft.world.item.Item output) {
        ore(writer, name, tagId, new ItemStack(output), PEROXIDE);
    }

    /** Руда по forge-тегу с заданной кислотой, baseTime, productivity 0.05. */
    private static void ore(Consumer<FinishedRecipe> writer, String name, String tagId,
                            net.minecraft.world.item.Item output, FluidStack acid) {
        ore(writer, name, tagId, new ItemStack(output), acid);
    }

    /** Руда по forge-тегу с заданной кислотой, baseTime, productivity 0.05 (ItemStack-перегрузка). */
    private static void ore(Consumer<FinishedRecipe> writer, String name, String tagId,
                            ItemStack output, FluidStack acid) {
        CrystallizerRecipeBuilder.crystallizerRecipe(
                        tagId, 1, acid, output, BASE_TIME, 0.05f)
                .save(writer, "crystallizer/ore_" + name);
    }

    private static FluidStack fluid(ModFluids.FluidEntry entry, int amountMb) {
        return FluidStack.create(entry.getSource(), (long) amountMb);
    }

    // ─── Neue Grundgestein-Erzkette (Original CrystallizerRecipes l.146-201) ──────────────
    // Fuer jeden der 6 Erztypen 37 Rezepte: Waschen (Wasser), Saeure-/Loesungsmittel-/Radiobad, Anreicherung
    // (Wasserstoff → primary_first, Chlor → primary_second) und Kruemel → Basis.

    private static final String[] BEDROCK_TYPES = {"light", "heavy", "rare", "actinide", "nonmetal", "crystal"};

    private static void bedrockChain(Consumer<FinishedRecipe> writer) {
        final int bedrock = 200, washing = 100;
        for (String t : BEDROCK_TYPES) {
            br(writer, t, "base", 1, ModFluids.WATER, 250, "base_washed", washing);
            br(writer, t, "base_roasted", 1, ModFluids.WATER, 250, "base_washed", washing);

            br(writer, t, "primary", 1, ModFluids.SULFURIC_ACID, 250, "primary_sulfuric", bedrock);
            br(writer, t, "primary_roasted", 1, ModFluids.SULFURIC_ACID, 250, "primary_sulfuric", bedrock);

            br(writer, t, "primary", 1, ModFluids.SOLVENT, 250, "primary_solvent", bedrock);
            br(writer, t, "primary_roasted", 1, ModFluids.SOLVENT, 250, "primary_solvent", bedrock);
            br(writer, t, "primary_nosulfuric", 1, ModFluids.SOLVENT, 250, "primary_solvent", bedrock);

            br(writer, t, "primary", 1, ModFluids.RADIOSOLVENT, 250, "primary_rad", bedrock);
            br(writer, t, "primary_roasted", 1, ModFluids.RADIOSOLVENT, 250, "primary_rad", bedrock);
            br(writer, t, "primary_nosulfuric", 1, ModFluids.RADIOSOLVENT, 250, "primary_rad", bedrock);
            br(writer, t, "primary_nosolvent", 1, ModFluids.RADIOSOLVENT, 250, "primary_rad", bedrock);

            for (String kind : new String[] {"sulfuric", "solvent", "rad"}) {
                br(writer, t, kind + "_byproduct", 4, ModFluids.WATER, 250, kind + "_washed", washing);
                br(writer, t, kind + "_roasted", 4, ModFluids.WATER, 250, kind + "_washed", washing);
                br(writer, t, kind + "_arc", 4, ModFluids.WATER, 250, kind + "_washed", washing);
            }

            String[] primaries = {"primary", "primary_roasted", "primary_sulfuric", "primary_nosulfuric",
                    "primary_solvent", "primary_nosolvent", "primary_rad", "primary_norad"};
            for (String p : primaries) br(writer, t, p, 1, ModFluids.HYDROGEN, 250, "primary_first", bedrock);
            for (String p : primaries) br(writer, t, p, 1, ModFluids.CHLORINE, 250, "primary_second", bedrock);

            br(writer, t, "crumbs", 64, ModFluids.SLOP, 1000, "base", bedrock);
        }
    }

    private static net.minecraft.world.item.Item bedrockOre(String grade, String type) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hbm_m", "bedrock_ore_" + grade + "_" + type));
    }

    /** {@code count}× Erz der Stufe {@code from} + Fluessigkeit → 1× Stufe {@code to}; fehlende Items werden uebersprungen. */
    private static void br(Consumer<FinishedRecipe> writer, String type, String from, int count, ModFluids.FluidEntry fluid, int mB,
                           String to, int duration) {
        net.minecraft.world.item.Item in = bedrockOre(from, type), out = bedrockOre(to, type);
        if (in == Items.AIR || out == Items.AIR) return;
        String fluidName = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getSource()).getPath();
        CrystallizerRecipeBuilder.crystallizerRecipe(in, count, FluidStack.create(fluid.getSource(), mB), new ItemStack(out), duration, 0F)
                .save(writer, "crystallizer/bedrock/" + type + "_" + from + "_" + fluidName);
    }

}
//?}

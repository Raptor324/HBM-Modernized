package com.hbm_m.datagen.recipes.custom;
//? if forge {
import java.util.function.Consumer;

import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.item.tags_and_tiers.ModTags;

import net.minecraft.data.recipes.FinishedRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Generates all press recipes (plates, wires, circuits).
 *
 * <p>Использует {@code save(writer, "id")} из {@link BaseRecipeBuilder} —
 * Stonecutter-блоки с {@code ResourceLocation} больше не нужны: хелпер сам
 * строит id через {@code RefStrings.MODID} с учётом версии MC.</p>
 */
public final class PressRecipeGenerator {

    private PressRecipeGenerator() {
    }

    public static void generate(Consumer<FinishedRecipe> writer) {
        generateFlat(writer);
        generatePrinting(writer);
        generatePlates(writer);
        generateWires(writer);
        generateCircuits(writer);
    }

    /** 1:1 PressRecipes PRINTING1-8: Papier + Druckstempel = Seite. */
    private static void generatePrinting(Consumer<FinishedRecipe> writer) {
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE1.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING1.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page1");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE2.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING2.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page2");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE3.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING3.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page3");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE4.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING4.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page4");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE5.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING5.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page5");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE6.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING6.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page6");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE7.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING7.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page7");
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.PAGE_OF_PAGE8.get()))
                .stamp(ModItems.STAMP_BOOK_PRINTING8.get())
                .material(Items.PAPER)
                .save(writer, "page_of_page8");
    }

    private static void generateFlat(Consumer<FinishedRecipe> writer) {
        // Ported from 1.7.10 PressRecipes.java (StampType.FLAT).
        // Biomass/ball_resin/sawdust hier (ComparableStack-Eingaben des Originals — konkrete Items);
        // die OreDict-Eingaben liegen in OrigMachineRecipeGenerator, Meteoriten-Schwert-Kette in
        // AnvilRecipeGenerator, C9/C50-Hülsen in OrigMachineRecipeGenerator.
        //
        // Die OreDictStack-Eingaben des Originals (NETHERQUARTZ/LAPIS/DIAMOND/EMERALD dust,
        // COAL/LIGNITE dust, ANY_COKE gem) sind bewusst NICHT hier item-spezifisch portiert:
        // OrigMachineRecipeGenerator legt sie als tag-basierte Rezepte (orig_machines/press/*)
        // an — der Original-OreDictStack entspricht dem Tag, nicht dem Einzelitem. Item-Duplikate
        // wurden entfernt, damit JEI genau einen Eintrag je Original-Rezept zeigt
        // (Original: HashMap<Pair<AStack, StampType>, ItemStack> — keine Duplikate).

        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.BIOMASS_COMPRESSED.get()))
                .stamp(ModTags.Items.STAMPS_FLAT)
                .material(ModItems.BIOMASS.get())
                .save(writer, "biomass_compressed");

        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.BALL_RESIN.get()))
                .stamp(ModTags.Items.STAMPS_FLAT)
                .material(net.minecraft.world.level.block.Blocks.JUNGLE_LOG)
                .save(writer, "ball_resin");

        // Брикет из опилок (ориг.: ComparableStack(powder_sawdust) — конкретный предмет, не OreDict)
        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.SAWDUST_BRIQUETTE.get()))
                .stamp(ModTags.Items.STAMPS_FLAT)
                .material(ModItems.POWDER_SAWDUST.get())
                .save(writer, "sawdust_briquette");
    }

    private static void generatePlates(Consumer<FinishedRecipe> writer) {
        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.IRON, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(Items.IRON_INGOT)
                .save(writer, "plate_iron");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.COPPER, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(OreDictIngredients.oreTag("oredict/ingot/copper"))
                .save(writer, "plate_copper");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.GOLD, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(Items.GOLD_INGOT)
                .save(writer, "plate_gold");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.STEEL, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.INGOT))
                .save(writer, "plate_steel");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.LEAD, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.INGOT))
                .save(writer, "plate_lead");

        // ADVANCED_ALLOY bewusst NICHT pressbar: Original PressRecipes hat keinen PLATE-Eintrag
        // dafür — MAT_ALLOY ist im Original (Mats.java:155) auskommentiert.

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.SATURNITE, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.SATURNITE, MaterialShape.INGOT))
                .save(writer, "plate_saturnite");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.SCHRABIDIUM, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.INGOT))
                .save(writer, "plate_schrabidium");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.TITANIUM, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.TITANIUM, MaterialShape.INGOT))
                .save(writer, "plate_titanium");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.ALUMINUM, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.ALUMINUM, MaterialShape.INGOT))
                .save(writer, "plate_aluminium");

        // GUNSTEEL bewusst NICHT pressbar: ein GUNSTEEL-Material existiert im 1.7.10-Original
        // nicht („gunsteel" ist nur der Texturname der Weaponsteel-Items) — kein Rezept dort.

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.COMBINE_STEEL, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.COMBINE_STEEL, MaterialShape.INGOT))
                .save(writer, "plate_combine_steel");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.GUNMETAL, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.GUNMETAL, MaterialShape.INGOT))
                .save(writer, "plate_gunmetal");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.DURA_STEEL, MaterialShape.PLATE, 1))
                .stamp(ModTags.Items.STAMPS_PLATE)
                .material(ModMaterialItems.item(ModMaterials.DURA_STEEL, MaterialShape.INGOT))
                .save(writer, "plate_dura_steel");
    }

    private static void generateWires(Consumer<FinishedRecipe> writer) {
        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.COPPER, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(OreDictIngredients.oreTag("oredict/ingot/copper"))
                .save(writer, "wire_copper");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.GOLD, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(Items.GOLD_INGOT)
                .save(writer, "wire_gold");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.ALUMINIUM, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.ALUMINUM, MaterialShape.INGOT))
                .save(writer, "wire_aluminium");

        // ADVANCED_ALLOY bewusst NICHT zu WIRE verpresst: MAT_ALLOY im Original auskommentiert
        // (Mats.java:155), daher auch kein WIRE-Autogen — siehe Kommentar in generatePlates.

        // Ориг. автоген: MAT_CARBON hat WIRE-autogen (Mats.java:67), CARBON.ingot = ingot_graphite
        // (OreDictManager:404) — Eingabe ist der Graphitbarren, nicht Blei.
        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.CARBON, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.GRAPHITE, MaterialShape.INGOT))
                .save(writer, "wire_carbon");

        // Original PressRecipes Drahtschleife: Pb hat WIRE-Autogen + Barren
        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.LEAD, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.INGOT))
                .save(writer, "wire_lead");

        // Eisen -> WIRE bewusst NICHT portiert: die WIRE-Autogen-Materialien der Original-
        // Drahtschleife (PressRecipes.java:93-97; Mats.java:67,76,111,119-122,134,153,154,165)
        // enthalten kein Eisen — das Item wire_fine wird hier nur für MAT_STEEL/MINGRADE genutzt.

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.MAGNETIZED_TUNGSTEN, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.MAGNETIZED_TUNGSTEN, MaterialShape.INGOT))
                .save(writer, "wire_magnetized_tungsten");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.RED_COPPER, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.RED_COPPER, MaterialShape.INGOT))
                .save(writer, "wire_red_copper");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.SCHRABIDIUM, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.SCHRABIDIUM, MaterialShape.INGOT))
                .save(writer, "wire_schrabidium");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.TUNGSTEN, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.TUNGSTEN, MaterialShape.INGOT))
                .save(writer, "wire_tungsten");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.STEEL, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.INGOT))
                .save(writer, "wire_steel");

        PressRecipeBuilder.pressRecipe(ModMaterialItems.stack(ModMaterials.ZIRCONIUM, MaterialShape.WIRE, 8))
                .stamp(ModTags.Items.STAMPS_WIRE)
                .material(ModMaterialItems.item(ModMaterials.ZIRCONIUM, MaterialShape.INGOT))
                .save(writer, "wire_zirconium");

        PressRecipeBuilder.pressRecipe(new ItemStack(ModItems.SILICON_CIRCUIT.get()))
                .stamp(ModTags.Items.STAMPS_CIRCUIT)
                .material(ModMaterialItems.item(ModMaterials.SILICON, MaterialShape.BILLET))
                .save(writer, "silicon_circuit");
    }

    private static void generateCircuits(Consumer<FinishedRecipe> writer) {
    }
}
//?}

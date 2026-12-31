package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.PartTabMetaItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.recipe.AnvilRecipe;
import com.hbm_m.recipe.PlasmaForgeRecipe;
import com.hbm_m.recipe.CrucibleSmeltingRecipe;
import com.hbm_m.recipe.PressRecipe;
import com.hbm_m.util.SimpleCraftingContainer;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class CommonResourceTagsGameTest {
    private static void eachMember(String path, java.util.function.Consumer<Item> test) {
        var tag = ItemTags.create(common(path));
        int matches = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!new ItemStack(item).is(tag)) continue;
            test.accept(item);
            matches++;
        }
        if (matches == 0) throw new GameTestAssertException("Empty common tag " + path);
    }

    @GameTest(template = "empty3x3x3", batch = "resource_tags", timeoutTicks = 100)
    public static void taggedMachineInputs(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        for (String base : new String[]{"iron", "lead"}) {
            var id = ResourceLocation.parse("hbm_m:anvil/smithing/anvil_steel" + (base.equals("lead") ? "_2" : ""));
            var upgrade = (AnvilRecipe) RecipeHooks.getRecipeByKey(manager, id)
                    .orElseThrow(() -> new GameTestAssertException("Missing upgrade " + id));
            var input = base.equals("lead") ? ModBlocks.ANVIL_LEAD : ModBlocks.ANVIL_IRON;
            if (!upgrade.getLeft().matches(new ItemStack(input.get()))) {
                throw new GameTestAssertException("Wrong base anvil for " + id);
            }
            eachMember("ingots/steel", item -> {
                if (!upgrade.getRight().matches(new ItemStack(item, 10))
                        || upgrade.getRight().matches(new ItemStack(item, 9)) || upgrade.amountConsumed(1) != 10) {
                    throw new GameTestAssertException("Expected ten " + item + " for " + id);
                }
            });
        }
        var alloy = (AnvilRecipe) RecipeHooks.getRecipeByKey(manager,
                ResourceLocation.parse("hbm_m:anvil/smithing/gunmetal_ingot")).orElseThrow();
        eachMember("ingots/aluminum", item -> {
            if (!alloy.getRight().matches(new ItemStack(item))) {
                throw new GameTestAssertException("Gunmetal recipe rejected " + item);
            }
        });
        var mold = (AnvilRecipe) RecipeHooks.getRecipeByKey(manager,
                ResourceLocation.parse("hbm_m:anvil/smithing/mold_11")).orElseThrow();
        eachMember("plates/iron", item -> {
            if (!mold.getLeft().matches(new ItemStack(item, 9)) || mold.getLeft().matches(new ItemStack(item, 8))
                    || mold.amountConsumed(0) != 0) {
                throw new GameTestAssertException("Mold must retain nine " + item);
            }
        });
        var forge = (PlasmaForgeRecipe) RecipeHooks.getRecipeByKey(manager,
                ResourceLocation.parse("hbm_m:plasma_forge/exsteelplating")).orElseThrow();
        var plates = forge.getItemInputs().get(1);
        eachMember("plates/titanium", item -> {
            if (plates.count() != 4 || !plates.ingredient().test(new ItemStack(item))) {
                throw new GameTestAssertException("Expected four titanium plates, got " + item);
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "resource_tags", timeoutTicks = 100)
    public static void titaniumPigment(GameTestHelper helper) {
        eachMember("dusts/titanium", item -> {
            var grid = grid(ModBlocks.PLATEMETAL_BASE.get().asItem(), 9);
            grid.setItem(4, new ItemStack(item));
            var level = helper.getLevel();
            var recipe = RecipeHooks.getCraftingRecipeFor(level, grid).orElseThrow();
            var result = RecipeHooks.assembleCrafting(recipe, grid, level);
            if (result.getItem() != ModBlocks.PLATEMETAL_LIGHT_GRAY.get().asItem() || result.getCount() != 8) {
                throw new GameTestAssertException("Wrong pigment output for " + item + ": " + result);
            }
        });
        helper.succeed();
    }

    private static SimpleCraftingContainer grid(Item item, int count) {
        var stacks = NonNullList.withSize(9, ItemStack.EMPTY);
        for (int i = 0; i < count; i++) stacks.set(i, new ItemStack(item));
        return new SimpleCraftingContainer(stacks, 3, 3);
    }

    private static Item craft(GameTestHelper helper, Item input, int count, Item expected, String tag) {
        var level = helper.getLevel();
        var grid = grid(input, count);
        var matches = RecipeHooks.getAllCraftingRecipesFor(level, grid);
        if (matches.isEmpty()) throw new GameTestAssertException("No recipe for " + count + "x " + input);
        Item result = null;
        for (var recipe : matches) {
            ItemStack output = RecipeHooks.assembleCrafting(recipe, grid, level);
            if (output.getCount() != (count == 9 ? 1 : 9)
                    || (output.getItem() != expected && (tag == null || !output.is(ItemTags.create(common(tag)))))
                    || (result != null && result != output.getItem())) {
                throw new GameTestAssertException("Unexpected craft for " + count + "x " + input
                        + ": " + output + ", expected " + expected + ", previous " + result);
            }
            result = output.getItem();
        }
        return result;
    }

    private static void roundTrip(GameTestHelper helper, String material, Item unit, Block block, String family) {
        String storage = "storage_blocks/" + material;
        String unitTag = family == null ? null : family + "/" + material;
        Item packed = craft(helper, unit, 9, block.asItem(), storage);
        Item unpacked = craft(helper, packed, 1, unit, unitTag);
        // Existing HBM stacks must remain usable when the pack prefers a different mod.
        if (packed != block.asItem()) craft(helper, block.asItem(), 1, unpacked, null);
        if (unpacked != unit) craft(helper, unpacked, 9, packed, null);
        var partial = grid(unit, 8);
        for (var recipe : RecipeHooks.getAllCraftingRecipesFor(helper.getLevel(), partial)) {
            var output = RecipeHooks.assembleCrafting(recipe, partial, helper.getLevel());
            if (output.is(ItemTags.create(common(storage)))) {
                throw new GameTestAssertException("Eight units of " + unit + " produced " + output);
            }
        }
    }

    @GameTest(template = "empty3x3x3", batch = "resource_tags", timeoutTicks = 100)
    public static void storageCrafting(GameTestHelper helper) {
        ModBlocks.INGOT_BLOCKS.forEach((mat, supplier) -> {
            var ingot = ModMaterialItems.ingotMaterial(mat);
            roundTrip(helper, mat.getId(), ModMaterialItems.item(ingot, MaterialShape.INGOT),
                    supplier.get(), mat == ingot ? "ingots" : null);
        });
        roundTrip(helper, "graphite", ModMaterialItems.item(ModMaterials.GRAPHITE, MaterialShape.INGOT), ModBlocks.BLOCK_GRAPHITE.get(), "ingots");
        roundTrip(helper, "asbestos", ModMaterialItems.item(ModMaterials.ASBESTOS, MaterialShape.INGOT), ModBlocks.BLOCK_ASBESTOS.get(), "ingots");
        roundTrip(helper, "rubber", ModMaterialItems.item(ModMaterials.RUBBER, MaterialShape.INGOT), ModBlocks.BLOCK_RUBBER.get(), "ingots");
        roundTrip(helper, "fluorite", ModItems.FLUORITE.get(), ModBlocks.BLOCK_FLUORITE.get(), "dusts");
        roundTrip(helper, "sulfur", ModItems.SULFUR.get(), ModBlocks.BLOCK_SULFUR.get(), "dusts");
        roundTrip(helper, "potassium_nitrate", ModItems.NITER.get(), ModBlocks.BLOCK_NITER.get(), "dusts");
        roundTrip(helper, "coal_coke", ModItems.COAL_COKE.get(), ModBlocks.BLOCK_COKE_COAL.get(), "gems");
        roundTrip(helper, "lithium", ModItems.LITHIUM.get(), ModBlocks.BLOCK_LITHIUM.get(), null);
        roundTrip(helper, "coltan", ModItems.FRAGMENT_COLTAN.get(), ModBlocks.BLOCK_COLTAN.get(), null);
        helper.succeed();
    }

    private static ResourceLocation common(String path) {
        //? if forge {
        return ResourceLocation.fromNamespaceAndPath("forge", path);
        //?} else {
        /*return ResourceLocation.fromNamespaceAndPath("c", path);
        *///?}
    }

    private static void check(Item item, String path, boolean expected) {
        if (new ItemStack(item).is(ItemTags.create(common(path))) != expected) {
            throw new GameTestAssertException(item + " in #" + common(path) + " expected " + expected);
        }
    }

    private static void both(Block block, String path) {
        if (!block.defaultBlockState().is(BlockTags.create(common(path)))) {
            throw new GameTestAssertException(block + " missing from #" + common(path));
        }
        check(block.asItem(), path, true);
    }

    @GameTest(template = "empty3x3x3", batch = "resource_tags", timeoutTicks = 100)
    public static void storageAndOres(GameTestHelper helper) {
        ModBlocks.INGOT_BLOCKS.forEach((mat, supplier) -> {
            both(supplier.get(), "storage_blocks");
            both(supplier.get(), "storage_blocks/" + mat.getId());
        });
        both(ModBlocks.BLOCK_GRAPHITE.get(), "storage_blocks/graphite");
        both(ModBlocks.BLOCK_SULFUR.get(), "storage_blocks/sulfur");
        both(ModBlocks.TUNGSTEN_ORE_DEEPSLATE.get(), "ores/tungsten");
        both(ModBlocks.TUNGSTEN_ORE_DEEPSLATE.get(), "ores_in_ground/deepslate");
        both(ModBlocks.NETHER_URANIUM_ORE.get(), "ores_in_ground/netherrack");
        check(ModBlocks.TUNGSTEN_ORE_DEEPSLATE.get().asItem(), "ores_in_ground/stone", false);
        Item enriched = PartTabMetaItems.get("ore_enriched_copper").get();
        check(enriched, "ores/copper", false);
        if (!new ItemStack(enriched).is(ItemTags.create(ResourceLocation.parse("hbm_m:oredict/ore/copper")))) {
            throw new GameTestAssertException("Enriched copper missing from HBM processing");
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "resource_tags", timeoutTicks = 100)
    public static void steelProcessing(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var press = RecipeHooks.getRecipeByKey(manager, ResourceLocation.parse("hbm_m:plate_steel"));
        if (press.isEmpty() || !(press.get() instanceof PressRecipe recipe)
                || !recipe.getIngredients().get(1).test(ModMaterialItems.stack(ModMaterials.STEEL, MaterialShape.INGOT, 1))
                || recipe.getIngredients().get(1).test(ModMaterialItems.stack(ModMaterials.LEAD, MaterialShape.INGOT, 1))) {
            throw new GameTestAssertException("Steel press material mismatch");
        }
        var crucible = RecipeHooks.getRecipeByKey(manager, ResourceLocation.parse("hbm_m:crucible_smelting/shape_steel_powder"));
        if (crucible.isEmpty() || !(crucible.get() instanceof CrucibleSmeltingRecipe melting)
                || !melting.matchesInput(ModMaterialItems.stack(ModMaterials.STEEL, MaterialShape.POWDER, 1))
                || melting.matchesInput(ModMaterialItems.stack(ModMaterials.STEEL, MaterialShape.POWDER_TINY, 1))
                || melting.getAmountQuanta() != 72) {
            throw new GameTestAssertException("Steel dust must yield exactly one ingot per full portion");
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "resource_tags", timeoutTicks = 100)
    public static void materialPortions(GameTestHelper helper) {
        check(ModItems.ALUMINUM_RAW.get(), "raw_materials/aluminum", true);
        check(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.POWDER), "dusts/steel", true);
        check(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.POWDER), "powders/steel", true);
        check(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.POWDER_TINY), "dusts/steel", false);
        check(ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.PLATE_CAST), "plates/steel", false);
        check(ModMaterialItems.item(ModMaterials.ALUMINUM, MaterialShape.PLATE), "plates/aluminum", true);
        check(ModMaterialItems.item(ModMaterials.LEAD, MaterialShape.WIRE), "wires_fine/lead", true);
        check(ModMaterialItems.item(ModMaterials.CARBON, MaterialShape.WIRE), "wires_fine/lead", false);
        helper.succeed();
    }
}

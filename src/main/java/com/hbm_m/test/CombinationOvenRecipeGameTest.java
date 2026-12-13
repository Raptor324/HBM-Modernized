package com.hbm_m.test;

import com.hbm_m.blockentity.machines.MachineCombinationOvenBlockEntity;
import com.hbm_m.inventory.material.MaterialShapes;
import com.hbm_m.inventory.material.Mats;
import com.hbm_m.inventory.recipes.RotaryFurnaceRecipes;
import com.hbm_m.recipe.CombinationOvenRecipe;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * R10/R11 (Fehlerliste): Drehofen- und Kombinationsofen-Rezepte wie im Original {@code CombinationRecipes.registerDefaults()}.
 * Prueft, dass die normalen Rezepte (nicht nur die Grundgestein-Roestung) im Spiel geladen sind.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class CombinationOvenRecipeGameTest {

    private CombinationOvenRecipeGameTest() {}

    private static void expect(GameTestHelper h, ItemStack in, String outId, int outCount, String fluidId, int fluidAmount) {
        CombinationOvenRecipe r = MachineCombinationOvenBlockEntity.findRecipe(h.getLevel(), in);
        if (r == null) throw new GameTestAssertException("Kein Kombinationsofen-Rezept fuer " + in);
        ItemStack out = r.getOutput();
        String gotOut = out.isEmpty() ? "leer" : BuiltInRegistries.ITEM.getKey(out.getItem()).toString();
        if (!gotOut.equals(outId) || (!out.isEmpty() && out.getCount() != outCount))
            throw new GameTestAssertException(in + ": Ausgabe " + gotOut + " x" + out.getCount() + ", erwartet " + outId + " x" + outCount);
        int gotAmount = r.getOutputFluidAmount();
        String gotFluid = gotAmount == 0 ? "keins" : BuiltInRegistries.FLUID.getKey(r.getOutputFluid()).toString();
        if (!gotFluid.equals(fluidId) || gotAmount != fluidAmount)
            throw new GameTestAssertException(in + ": Fluid " + gotFluid + " " + gotAmount + " mB, erwartet " + fluidId + " " + fluidAmount + " mB");
    }

    @GameTest(template = "empty3x3x3", batch = "combination_oven")
    public static void combinationOvenOriginalRecipes(GameTestHelper h) {
        expect(h, new ItemStack(Items.COAL), "hbm_m:coal_coke", 1, "hbm_m:coalcreosote", 100);
        expect(h, new ItemStack(Items.OAK_LOG), "minecraft:charcoal", 1, "hbm_m:woodoil", 250);
        expect(h, new ItemStack(Items.SUGAR_CANE), "minecraft:sugar", 2, "hbm_m:ethanol", 50);
        expect(h, new ItemStack(Items.CLAY), "minecraft:bricks", 1, "keins", 0);
        expect(h, new ItemStack(Items.GLOWSTONE_DUST), "hbm_m:sulfur", 1, "hbm_m:chlorine", 100);
        h.succeed();
    }

    /** Original {@code RotaryFurnaceRecipes}: 9 Eisen-Fragmente + Kohle/Koks (+ Flussmittel) zu 2/3/4 Stahl. */
    @GameTest(template = "empty3x3x3", batch = "combination_oven")
    public static void rotaryFurnaceSteelFromFragments(GameTestHelper h) {
        ItemStack fragments = new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hbm_m", "bedrock_ore_fragment_iron")), 9);
        ItemStack coke = new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hbm_m", "coal_coke")));
        ItemStack flux = new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("hbm_m", "flux_powder")));
        steel(h, 2, fragments, new ItemStack(Items.COAL));
        steel(h, 3, fragments, coke);
        steel(h, 4, fragments, coke, flux);
        h.succeed();
    }

    private static void steel(GameTestHelper h, int ingots, ItemStack... in) {
        RotaryFurnaceRecipes.RotaryFurnaceRecipe r = RotaryFurnaceRecipes.getRecipe(h.getLevel(), in);
        if (r == null) throw new GameTestAssertException("Kein Drehofen-Rezept fuer " + java.util.Arrays.toString(in));
        if (r.output.material != Mats.MAT_STEEL || r.output.amount != MaterialShapes.INGOT.q(ingots))
            throw new GameTestAssertException(java.util.Arrays.toString(in) + ": " + r.output.material + " " + r.output.amount + ", erwartet " + ingots + " Stahl");
    }
}

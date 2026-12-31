package com.hbm_m.test;

import com.hbm_m.platform.recipe.RecipeHooks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * R6 (bug list): the assembler only knows the original recipes ({@code assembler/...}).
 * Older port duplicates with different ingredients (root folder) must no longer be loaded; the result
 * must still be craftable via the original recipe.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class AssemblerRecipeOriginalGameTest {

    private AssemblerRecipeOriginalGameTest() {}

    /** {old double path, original path, result} */
    private static final String[][] CASES = {
            {"zirnox", "assembler/cirnox", "hbm_m:zirnox"},
            {"turret_chekhov", "assembler/turretchekhov", "hbm_m:turret_chekhov"},
            {"blast_door", "assembler/blastdoor", "hbm_m:blast_door"},
            {"pa_coil_gold", "assembler/pagold", "hbm_m:pa_coil_gold"},
            {"fusionblanket", "assembler/fusionblanket", "hbm_m:fusion_component_blanket"},
    };

    @GameTest(template = "empty3x3x3", batch = "assembler_original")
    public static void assemblerOnlyOriginalRecipes(GameTestHelper h) {
        var rm = h.getLevel().getRecipeManager();
        for (String[] c : CASES) {
            if (RecipeHooks.getRecipeByKey(rm, ResourceLocation.fromNamespaceAndPath("hbm_m", c[0])).isPresent())
                throw new GameTestAssertException("Altes Doppel-Rezept noch geladen: hbm_m:" + c[0]);
            var orig = RecipeHooks.getRecipeByKey(rm, ResourceLocation.fromNamespaceAndPath("hbm_m", c[1]));
            if (orig.isEmpty() || !(orig.get() instanceof com.hbm_m.recipe.AssemblerRecipe r))
                throw new GameTestAssertException("Original-Rezept fehlt: hbm_m:" + c[1]);
            ItemStack out = r.getResultItemSafe();
            String got = BuiltInRegistries.ITEM.getKey(out.getItem()).toString();
            if (!got.equals(c[2])) throw new GameTestAssertException("hbm_m:" + c[1] + " baut " + got + " statt " + c[2]);
        }
        h.succeed();
    }
}

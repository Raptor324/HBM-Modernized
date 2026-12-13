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
 * R6 (Fehlerliste): die Montagemaschine kennt nur noch die Original-Rezepte ({@code assembler/...}).
 * Die aelteren Port-Doppel mit anderen Zutaten (Hauptordner) duerfen nicht mehr geladen sein; das Ergebnis
 * muss weiter ueber das Original-Rezept baubar sein.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class AssemblerRecipeOriginalGameTest {

    private AssemblerRecipeOriginalGameTest() {}

    /** {alter Doppel-Pfad, Original-Pfad, Ergebnis} */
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

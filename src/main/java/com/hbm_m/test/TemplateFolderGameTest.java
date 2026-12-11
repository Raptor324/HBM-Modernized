package com.hbm_m.test;

import com.hbm_m.item.ModItems;
import com.hbm_m.util.TemplateCraftingCosts;

import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Discord-Meldung: Vorlagenordner gab trotz Papier und Farbstoff keine Vorlage aus. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class TemplateFolderGameTest {

    private TemplateFolderGameTest() {}

    private static void check(boolean ok, String msg) {
        if (!ok) throw new GameTestAssertException(msg);
    }

    @GameTest(template = "empty3x3x3", batch = "template_folder")
    public static void templateFolder_paperAndDyePay(GameTestHelper h) {
        NonNullList<Ingredient> cost = TemplateCraftingCosts.getCostForTemplate(new ItemStack(Items.IRON_INGOT));
        check(cost != null && cost.size() == 2, "Vorlagenkosten fehlen: " + cost);
        check(cost.get(0).test(new ItemStack(Items.PAPER)), "Papier wird nicht angenommen");
        for (var dye : new net.minecraft.world.item.Item[] { Items.RED_DYE, Items.BLACK_DYE, Items.WHITE_DYE, Items.INK_SAC, Items.LAPIS_LAZULI }) {
            check(cost.get(1).test(new ItemStack(dye)), "Farbstoff wird nicht angenommen: " + dye);
        }
        check(!cost.get(1).test(new ItemStack(Items.PAPER)), "Papier zaehlt faelschlich als Farbstoff");
        h.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "template_folder")
    public static void templateFolder_stampNeedsFlatStamp(GameTestHelper h) {
        NonNullList<Ingredient> cost = TemplateCraftingCosts.getCostForStamp(new ItemStack(ModItems.STAMP_IRON_PLATE.get()));
        check(cost != null && cost.size() == 1, "Stempelkosten fehlen: " + cost);
        check(cost.get(0).test(new ItemStack(ModItems.STAMP_IRON_FLAT.get())), "Flacher Eisenstempel wird nicht angenommen");
        check(!cost.get(0).test(new ItemStack(ModItems.STAMP_STONE_FLAT.get())), "Falscher Stempel wird angenommen");
        h.succeed();
    }
}

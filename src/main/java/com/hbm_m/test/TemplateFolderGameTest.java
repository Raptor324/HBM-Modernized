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

    private static net.minecraft.world.entity.player.Player survivalPlayer(GameTestHelper h) {
        //? if < 1.21.1 {
        return h.makeMockPlayer();
        //?} else {
        /*return h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    private static int count(net.minecraft.world.entity.player.Player p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(item)) n += s.getCount();
        return n;
    }

    /** Wie im Release-Stand: ohne Ordner in der Hand und bei leerem Paket gibt der Server nichts aus. */
    @GameTest(template = "empty3x3x3", batch = "template_folder")
    public static void templateFolder_serverNeedsFolderInHand(GameTestHelper h) {
        var p = survivalPlayer(h);
        p.getInventory().clearContent();
        p.getInventory().setItem(1, new ItemStack(Items.PAPER, 2));
        p.getInventory().setItem(2, new ItemStack(Items.RED_DYE, 2));
        var out = new ItemStack(Items.IRON_INGOT);

        com.hbm_m.network.GiveTemplateC2SPacket.handleSurvivalMode(p, out);
        check(count(p, ModItems.ASSEMBLY_TEMPLATE.get()) == 0 && count(p, Items.PAPER) == 2, "Vorlage ohne Ordner ausgegeben");

        p.getInventory().setItem(p.getInventory().selected, new ItemStack(ModItems.TEMPLATE_FOLDER.get()));
        com.hbm_m.network.GiveTemplateC2SPacket.handleSurvivalMode(p, ItemStack.EMPTY);
        check(count(p, Items.PAPER) == 2, "leeres Paket hat bezahlt");

        com.hbm_m.network.GiveTemplateC2SPacket.handleSurvivalMode(p, out);
        check(count(p, ModItems.ASSEMBLY_TEMPLATE.get()) == 1, "mit Ordner keine Vorlage");
        check(count(p, Items.PAPER) == 1 && count(p, Items.RED_DYE) == 1, "Kosten falsch abgezogen");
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

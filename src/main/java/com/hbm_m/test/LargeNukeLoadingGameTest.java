package com.hbm_m.test;

import java.util.List;
import java.util.function.Supplier;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.bomb.LargeNukeBlockEntity;
import com.hbm_m.inventory.menu.LargeNukeMenu;
import com.hbm_m.item.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Gadget, Little Boy, Ivy Mike and Tsar Bomba are loaded and unloaded by clicking in their menu. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class LargeNukeLoadingGameTest {

    private LargeNukeLoadingGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static Player makePlayer(GameTestHelper helper) {
        //? if < 1.21.1 {
        return helper.makeMockPlayer();
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    @GameTest(template = "empty3x3x3", batch = "large_nukes")
    public static void loadGadgetByMenu(GameTestHelper helper) {
        loadAndUnload(helper, ModBlocks.NUKE_GADGET, 6, List.of(
                ModItems.GADGET_WIREING.get(),
                ModItems.FAT_MAN_EXPLOSIVE.get(), ModItems.FAT_MAN_EXPLOSIVE.get(),
                ModItems.FAT_MAN_EXPLOSIVE.get(), ModItems.FAT_MAN_EXPLOSIVE.get(),
                ModItems.GADGET_CORE.get()));
    }

    @GameTest(template = "empty3x3x3", batch = "large_nukes")
    public static void loadLittleBoyByMenu(GameTestHelper helper) {
        loadAndUnload(helper, ModBlocks.NUKE_BOY, 5, List.of(
                ModItems.BOY_SHIELDING.get(), ModItems.BOY_TARGET.get(), ModItems.BOY_BULLET.get(),
                ModItems.BOY_PROPELLANT.get(), ModItems.BOY_IGNITER.get()));
    }

    @GameTest(template = "empty3x3x3", batch = "large_nukes")
    public static void loadMikeByMenu(GameTestHelper helper) {
        loadAndUnload(helper, ModBlocks.NUKE_MIKE, 5, List.of(
                ModItems.EXPLOSIVE_LENSES.get(), ModItems.EXPLOSIVE_LENSES.get(),
                ModItems.EXPLOSIVE_LENSES.get(), ModItems.EXPLOSIVE_LENSES.get(),
                ModItems.FAT_MAN_CORE.get(),
                ModItems.MIKE_CORE.get(), ModItems.MIKE_DEUT.get(), ModItems.MIKE_COOLING_UNIT.get()));
    }

    @GameTest(template = "empty3x3x3", batch = "large_nukes")
    public static void loadTsarByMenu(GameTestHelper helper) {
        loadAndUnload(helper, ModBlocks.NUKE_TSAR, 5, List.of(
                ModItems.EXPLOSIVE_LENSES.get(), ModItems.EXPLOSIVE_LENSES.get(),
                ModItems.EXPLOSIVE_LENSES.get(), ModItems.EXPLOSIVE_LENSES.get(),
                ModItems.FAT_MAN_CORE.get(),
                ModItems.TSAR_CORE.get()));
    }

    /** @param readyAfter number of leading slots that already make the bomb ready; the rest only fill it up */
    private static void loadAndUnload(GameTestHelper helper, Supplier<Block> bomb, int readyAfter, List<Item> parts) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerLevel level = helper.getLevel();
        level.setBlock(pos, bomb.get().defaultBlockState(), Block.UPDATE_ALL);
        LargeNukeBlockEntity be = (LargeNukeBlockEntity) level.getBlockEntity(pos);
        check(be.getContainerSize() == parts.size(), "wrong slot count: " + be.getContainerSize());

        Player player = makePlayer(helper);
        LargeNukeMenu menu = (LargeNukeMenu) be.createMenu(1, player.getInventory(), player);

        for (int slot = 0; slot < parts.size(); slot++) {
            check(be.isReady() == (slot >= readyAfter), "wrong ready state with " + slot + " parts");
            check(!be.isFilled(), "full with only " + slot + " parts");

            click(menu, player, slot, new ItemStack(Items.STONE));
            check(be.getItem(slot).isEmpty() && menu.getCarried().is(Items.STONE), "slot " + slot + " accepts stone");

            ItemStack part = new ItemStack(parts.get(slot));
            click(menu, player, slot, part.copy());
            check(be.getItem(slot).is(part.getItem()) && menu.getCarried().isEmpty(), "slot " + slot + " rejects its part");

            check(!be.canPlaceItem(slot, part), "open to automation: slot " + slot);
            for (Direction side : Direction.values()) {
                check(!be.canPlaceItemThroughFace(slot, part, side), "open to automation: slot " + slot + ", " + side);
            }
        }
        for (Direction side : Direction.values()) check(be.getSlotsForFace(side).length == 0, "slots exposed on " + side);
        check(be.isReady(), "fully loaded bomb is not ready");
        check(be.isFilled() || readyAfter == parts.size(), "fully loaded bomb is not filled");

        for (int slot = parts.size() - 1; slot >= 0; slot--) {
            click(menu, player, slot, ItemStack.EMPTY);
            check(menu.getCarried().is(parts.get(slot)) && be.getItem(slot).isEmpty(), "cannot take the part out of slot " + slot);
            check(be.isReady() == (slot >= readyAfter), "wrong ready state after unloading slot " + slot);
        }
        check(be.isEmpty(), "bomb is not empty after unloading");

        level.removeBlock(pos, false);
        helper.succeed();
    }

    /** Left click on a bomb slot with {@code carried} on the cursor. */
    private static void click(LargeNukeMenu menu, Player player, int slot, ItemStack carried) {
        menu.setCarried(carried);
        menu.clicked(slot, 0, ClickType.PICKUP, player);
    }
}

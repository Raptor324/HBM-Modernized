package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.bomb.NukeFstbmbBlockEntity;
import com.hbm_m.inventory.menu.NukeFstbmbMenu;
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

/** FSTBMB: loaded and unloaded by clicking in its menu. The countdown is never started. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class FstbmbLoadingGameTest {

    private FstbmbLoadingGameTest() {}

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

    @GameTest(template = "empty3x3x3", batch = "fstbmb")
    public static void loadWithSparkBattery(GameTestHelper helper) {
        loadAndUnload(helper, ModItems.BATTERY_SPARK.get(), 1);
    }

    @GameTest(template = "empty3x3x3", batch = "fstbmb")
    public static void loadWithTrixiteBattery(GameTestHelper helper) {
        loadAndUnload(helper, ModItems.BATTERY_TRIXITE.get(), 2);
    }

    private static void loadAndUnload(GameTestHelper helper, Item battery, int batteryType) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerLevel level = helper.getLevel();
        level.setBlock(pos, ModBlocks.NUKE_FSTBMB.get().defaultBlockState(), Block.UPDATE_ALL);
        NukeFstbmbBlockEntity be = (NukeFstbmbBlockEntity) level.getBlockEntity(pos);
        Player player = makePlayer(helper);
        NukeFstbmbMenu menu = (NukeFstbmbMenu) be.createMenu(1, player.getInventory(), player);
        Item egg = ModItems.EGG_BALEFIRE.get();

        expectLoaded(be, false, "empty");

        // egg only
        reject(menu, be, player, 0, Items.STONE);
        reject(menu, be, player, 0, battery);
        insert(menu, be, player, 0, egg);
        expectLoaded(be, false, "egg only");
        be.handleButtonPacket(0, 0);
        check(!be.started, "countdown starts without a battery");

        // both
        reject(menu, be, player, 1, Items.STONE);
        reject(menu, be, player, 1, egg);
        insert(menu, be, player, 1, battery);
        check(be.getBattery() == batteryType, "wrong battery type: " + be.getBattery());
        expectLoaded(be, true, "fully loaded");

        // battery only
        take(menu, be, player, 0, egg);
        expectLoaded(be, false, "battery only");
        take(menu, be, player, 1, battery);
        expectLoaded(be, false, "unloaded");
        check(be.isEmpty(), "not empty after unloading");

        for (int slot = 0; slot < NukeFstbmbBlockEntity.SLOTS; slot++) {
            ItemStack part = new ItemStack(slot == 0 ? egg : battery);
            check(!be.canPlaceItem(slot, part), "open to automation: slot " + slot);
            for (Direction side : Direction.values()) {
                check(!be.canPlaceItemThroughFace(slot, part, side), "open to automation: slot " + slot + ", " + side);
                check(be.getSlotsForFace(side).length == 0, "slots exposed on " + side);
            }
        }

        level.removeBlock(pos, false);
        helper.succeed();
    }

    private static void expectLoaded(NukeFstbmbBlockEntity be, boolean loaded, String when) {
        be.serverTick();
        check(be.isLoaded() == loaded && be.isReady() == loaded && be.loaded == loaded, "wrong loaded state: " + when);
    }

    private static void reject(NukeFstbmbMenu menu, NukeFstbmbBlockEntity be, Player player, int slot, Item item) {
        click(menu, player, slot, new ItemStack(item));
        check(be.getItem(slot).isEmpty() && menu.getCarried().is(item), "slot " + slot + " accepts " + item);
    }

    private static void insert(NukeFstbmbMenu menu, NukeFstbmbBlockEntity be, Player player, int slot, Item item) {
        click(menu, player, slot, new ItemStack(item));
        check(be.getItem(slot).is(item) && menu.getCarried().isEmpty(), "slot " + slot + " rejects " + item);
    }

    private static void take(NukeFstbmbMenu menu, NukeFstbmbBlockEntity be, Player player, int slot, Item item) {
        click(menu, player, slot, ItemStack.EMPTY);
        check(be.getItem(slot).isEmpty() && menu.getCarried().is(item), "cannot take " + item + " out of slot " + slot);
    }

    /** Left click on a bomb slot with {@code carried} on the cursor. */
    private static void click(NukeFstbmbMenu menu, Player player, int slot, ItemStack carried) {
        menu.setCarried(carried);
        menu.clicked(slot, 0, ClickType.PICKUP, player);
    }
}

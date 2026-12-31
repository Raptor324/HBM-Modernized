package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.AnvilBlockEntity;
import com.hbm_m.inventory.menu.AnvilMenu;
import com.hbm_m.item.ModItems;
import com.hbm_m.platform.BlockHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class AnvilGameTest {
    private static final int LEFT = 36, RIGHT = 37, RESULT = 38;

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static void expect(ItemStack stack, Item item, int count) {
        check(count == 0 ? stack.isEmpty() : stack.is(item) && stack.getCount() == count,
                "Expected " + count + " " + item + ", got " + stack);
    }

    private static Player player(GameTestHelper helper) {
        //? if < 1.21.1 {
        return helper.makeMockPlayer();
        //?} else {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        *///?}
    }

    private static AnvilMenu open(GameTestHelper helper, Player player) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlock(pos, ModBlocks.ANVIL_IRON.get().defaultBlockState(), 3);
        return new AnvilMenu(1, player.getInventory(), level.getBlockEntity(pos));
    }

    private static void prepareMold(AnvilMenu menu) {
        menu.getSlot(LEFT).set(new ItemStack(Items.IRON_INGOT));
        menu.getSlot(RIGHT).set(new ItemStack(ModItems.MOLD_BASE.get()));
        expect(menu.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
    }

    private static void sync(AnvilBlockEntity source, AnvilBlockEntity mirror) {
        //? if < 1.21.1 {
        CompoundTag tag = source.getUpdateTag();
        mirror.handleUpdateTag(tag);
        //?} else {
        /*var registries = source.getLevel().registryAccess();
        CompoundTag tag = source.getUpdateTag(registries);
        mirror.handleUpdateTag(tag, registries);
        *///?}
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilBlockUpdateAfterMenuSync(GameTestHelper helper) {
        var menu = open(helper, player(helper));
        var source = menu.blockEntity;
        // A detached mirror cannot calculate recipes locally. Apply the menu result first.
        var mirror = new AnvilBlockEntity(source.getBlockPos(), source.getBlockState());
        prepareMold(menu);
        mirror.getItemHandler().setStackInSlot(2, menu.getSlot(RESULT).getItem().copy());
        sync(source, mirror);
        sync(source, mirror);
        expect(mirror.getItemHandler().getStackInSlot(2), ModItems.MOLD_INGOT.get(), 1);
        menu.getSlot(LEFT).set(new ItemStack(Items.GOLD_NUGGET));
        sync(source, mirror);
        expect(mirror.getItemHandler().getStackInSlot(2), ModItems.MOLD_NUGGET.get(), 1);
        menu.getSlot(RIGHT).set(ItemStack.EMPTY);
        sync(source, mirror);
        expect(mirror.getItemHandler().getStackInSlot(2), Items.AIR, 0);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilSaveAndReopen(GameTestHelper helper) {
        var player = player(helper);
        var menu = open(helper, player);
        prepareMold(menu);
        var source = menu.blockEntity;
        var saved = BlockHooks.saveWithoutMetadata(source);
        expect(menu.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
        var restored = new AnvilBlockEntity(source.getBlockPos(), source.getBlockState());
        BlockHooks.loadCustomOnly(restored, saved, helper.getLevel().registryAccess());
        expect(restored.getItemHandler().getStackInSlot(2), Items.AIR, 0);
        restored.setLevel(helper.getLevel());
        var reopened = new AnvilMenu(2, player.getInventory(), restored);
        expect(reopened.getSlot(LEFT).getItem(), Items.IRON_INGOT, 1);
        expect(reopened.getSlot(RIGHT).getItem(), ModItems.MOLD_BASE.get(), 1);
        expect(reopened.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilInvalidInputsAndAccess(GameTestHelper helper) {
        var player = player(helper);
        var menu = open(helper, player);
        var output = menu.getSlot(RESULT);
        check(!output.mayPlace(new ItemStack(Items.STONE)), "Writable smithing output");
        check(menu.blockEntity.getItemHandler(null) == null, "Exposed unpaid preview");
        menu.getSlot(RIGHT).set(new ItemStack(ModItems.MOLD_BASE.get()));
        expect(output.getItem(), Items.AIR, 0);
        menu.getSlot(LEFT).set(new ItemStack(Items.DIRT));
        expect(output.getItem(), Items.AIR, 0);
        menu.clicked(RESULT, 0, ClickType.PICKUP, player);
        expect(menu.getCarried(), Items.AIR, 0);
        expect(menu.getSlot(RIGHT).getItem(), ModItems.MOLD_BASE.get(), 1);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilTakeTwice(GameTestHelper helper) {
        var player = player(helper);
        var menu = open(helper, player);
        prepareMold(menu);
        menu.clicked(RESULT, 0, ClickType.PICKUP, player);
        expect(menu.getCarried(), ModItems.MOLD_INGOT.get(), 1);
        expect(menu.getSlot(RIGHT).getItem(), Items.AIR, 0);
        expect(menu.getSlot(RESULT).getItem(), Items.AIR, 0);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.getSlot(RIGHT).set(new ItemStack(ModItems.MOLD_BASE.get()));
        expect(menu.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
        menu.clicked(RESULT, 0, ClickType.PICKUP, player);
        expect(menu.getSlot(0).getItem(), ModItems.MOLD_INGOT.get(), 1);
        expect(menu.getCarried(), ModItems.MOLD_INGOT.get(), 1);
        expect(menu.getSlot(LEFT).getItem(), Items.IRON_INGOT, 1);
        expect(menu.getSlot(RIGHT).getItem(), Items.AIR, 0);
        expect(menu.getSlot(RESULT).getItem(), Items.AIR, 0);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilQuickMove(GameTestHelper helper) {
        var player = player(helper);
        var menu = open(helper, player);
        menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT));
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        for (int i = 1; i <= 2; i++) {
            menu.getSlot(1).set(new ItemStack(ModItems.MOLD_BASE.get()));
            menu.clicked(1, 0, ClickType.QUICK_MOVE, player);
            expect(menu.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
            menu.clicked(RESULT, 0, ClickType.QUICK_MOVE, player);
            int count = player.getInventory().countItem(ModItems.MOLD_INGOT.get());
            check(count == i, "Expected " + i + " molds, got " + count);
        }
        menu.clicked(LEFT, 0, ClickType.QUICK_MOVE, player);
        check(player.getInventory().countItem(Items.IRON_INGOT) == 1, "Lost mold pattern");
        for (int i = LEFT; i <= RESULT; i++) expect(menu.getSlot(i).getItem(), Items.AIR, 0);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilTwoViewers(GameTestHelper helper) {
        var first = player(helper);
        var second = player(helper);
        var menu = open(helper, first);
        prepareMold(menu);
        var other = new AnvilMenu(2, second.getInventory(), menu.blockEntity);
        expect(other.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
        menu.clicked(RESULT, 0, ClickType.PICKUP, first);
        other.clicked(RESULT, 0, ClickType.PICKUP, second);
        expect(menu.getCarried(), ModItems.MOLD_INGOT.get(), 1);
        expect(other.getCarried(), Items.AIR, 0);
        expect(other.getSlot(RESULT).getItem(), Items.AIR, 0);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilFullInventory(GameTestHelper helper) {
        var player = player(helper);
        var menu = open(helper, player);
        prepareMold(menu);
        for (int i = 0; i < LEFT; i++) menu.getSlot(i).set(new ItemStack(Items.STONE, 64));
        menu.clicked(RESULT, 0, ClickType.QUICK_MOVE, player);
        expect(menu.getSlot(LEFT).getItem(), Items.IRON_INGOT, 1);
        expect(menu.getSlot(RIGHT).getItem(), ModItems.MOLD_BASE.get(), 1);
        expect(menu.getSlot(RESULT).getItem(), ModItems.MOLD_INGOT.get(), 1);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilCloseReturnsInputsOnce(GameTestHelper helper) {
        var player = player(helper);
        var menu = open(helper, player);
        prepareMold(menu);
        menu.removed(player);
        menu.removed(player);
        check(player.getInventory().countItem(Items.IRON_INGOT) == 1, "Wrong pattern refund");
        check(player.getInventory().countItem(ModItems.MOLD_BASE.get()) == 1, "Wrong blank refund");
        check(player.getInventory().countItem(ModItems.MOLD_INGOT.get()) == 0, "Free mold on close");
        for (int i = LEFT; i <= RESULT; i++) expect(menu.getSlot(i).getItem(), Items.AIR, 0);
        helper.succeed();
    }

    @GameTest(template = "empty5x5x5", batch = "anvil")
    public static void anvilBreakDropsOnlyInputs(GameTestHelper helper) {
        var menu = open(helper, player(helper));
        prepareMold(menu);
        var pos = menu.blockEntity.getBlockPos();
        var level = helper.getLevel();
        level.removeBlock(pos, false);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5));
        try {
            check(drops.size() == 2, "Expected two input drops, got " + drops);
            for (Item item : new Item[]{Items.IRON_INGOT, ModItems.MOLD_BASE.get()}) {
                check(drops.stream().anyMatch(e -> e.getItem().is(item) && e.getItem().getCount() == 1),
                        "Missing input drop " + item);
            }
        } finally {
            drops.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }
}

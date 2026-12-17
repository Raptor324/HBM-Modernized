package com.hbm_m.test;

import java.util.List;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.bomb.ThinManCharge;
import com.hbm_m.blockentity.bomb.NukeThinManBlockEntity;
import com.hbm_m.entity.effect.EntityFalloutRain;
import com.hbm_m.entity.logic.EntityNukeExplosionMK5;
import com.hbm_m.interfaces.IDetonatable;
import com.hbm_m.interfaces.IMultiblockPart;
import com.hbm_m.inventory.menu.NukeThinManMenu;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.radiation.ChunkRadiationManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Thin Man: placing, loading, crafting, and the three possible results of a detonation. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class ThinManGameTest {

    private ThinManGameTest() {}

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

    private static ItemStack billet(ModMaterials mat) {
        return new ItemStack(ModMaterialItems.item(mat, MaterialShape.BILLET));
    }

    /** Places a bomb facing north and loads it with {@code dirty} Pu-240 billets, the rest Pu-239. */
    private static BlockPos placeLoaded(GameTestHelper helper, int dirty) {
        BlockPos pos = helper.absolutePos(new BlockPos(7, 3, 7));
        ServerLevel level = helper.getLevel();
        level.setBlock(pos, ModBlocks.NUKE_THIN_MAN.get().defaultBlockState(), Block.UPDATE_ALL);
        NukeThinManBlockEntity be = (NukeThinManBlockEntity) level.getBlockEntity(pos);
        be.setItem(0, new ItemStack(ModItems.BOY_PROPELLANT.get()));
        be.setItem(1, new ItemStack(ModItems.BOY_IGNITER.get()));
        for (int i = 0; i < NukeThinManBlockEntity.PLUTONIUM_SLOTS; i++) {
            check(!be.isReady(), "ready with only " + i + " billets");
            be.setItem(2 + i, billet(i < dirty ? ModMaterials.PLUTONIUM240 : ModMaterials.PLUTONIUM239));
        }
        check(be.isReady(), "fully loaded bomb is not ready");
        return pos;
    }

    private static <T extends Entity> List<T> around(ServerLevel level, BlockPos pos, Class<T> type) {
        return level.getEntitiesOfClass(type, new AABB(pos).inflate(8D));
    }

    private static float rad(ServerLevel level, BlockPos pos) {
        return ChunkRadiationManager.getRadiation(level, pos.getX(), pos.getY(), pos.getZ());
    }

    @GameTest(template = "empty3x3x3", batch = "thin_man")
    public static void purityRules(GameTestHelper helper) {
        check(ThinManCharge.fizzleChance(0.01F) == 0F, "pure plutonium must never fizzle");
        check(ThinManCharge.fizzleChance(1F / 3F) == 1F, "reactor grade must always fizzle");
        float last = 0F;
        for (float s = 0.08F; s < 0.20F; s += 0.01F) {
            float c = ThinManCharge.fizzleChance(s);
            check(c > last && c < 1F, "chance must rise with the share, at " + s + ": " + c);
            last = c;
        }
        RandomSource random = RandomSource.create(1944L);
        float share = 0.135F;
        int fizzles = 0;
        for (int i = 0; i < 10000; i++) if (ThinManCharge.rollFizzle(share, random)) fizzles++;
        check(Math.abs(fizzles - 5000) < 250, "expected about half fizzles, got " + fizzles);
        check(ThinManCharge.pu240Share(billet(ModMaterials.PLUTONIUM241)) < 0F, "Pu-241 must not be accepted");
        check(ThinManCharge.pu240Share(new ItemStack(Blocks.STONE)) < 0F, "stone must not be accepted");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "thin_man")
    public static void recipeIsLoaded(GameTestHelper helper) {
        //? if < 26.1 {
        var id = ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, "assembler/thinman");
        check(helper.getLevel().getRecipeManager().byKey(id).isPresent(), "recipe missing: " + id);
        //?}
        helper.succeed();
    }

    /** Placed by hand: five cells in a row, opens as a menu, and breaking any cell removes all. */
    @GameTest(template = "empty15x7x15", batch = "thin_man")
    public static void placeLoadAndBreak(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = helper.absolutePos(new BlockPos(7, 1, 4));
        level.setBlock(floor, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);

        Player player = makePlayer(helper);
        player.setPos(floor.getX() + 0.5D, floor.getY() + 1D, floor.getZ() - 2.5D);
        player.setYRot(0F); // looks south, so the nose faces north towards the player
        ItemStack stack = new ItemStack(ModItems.NUKE_THIN_MAN.get());
        Vec3 hit = new Vec3(floor.getX() + 0.5D, floor.getY() + 1D, floor.getZ() + 0.5D);
        ((BlockItem) stack.getItem()).place(new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(hit, Direction.UP, floor, false)));

        BlockPos front = floor.above();
        BlockPos core = front.south(2);
        for (int i = 0; i < 5; i++) {
            BlockPos cell = front.south(i);
            if (cell.equals(core)) check(level.getBlockState(cell).is(ModBlocks.NUKE_THIN_MAN.get()), "no core at cell " + i);
            else check(level.getBlockEntity(cell) instanceof IMultiblockPart, "no part at cell " + i + ": " + level.getBlockState(cell));
        }
        check(level.getBlockState(front.north()).isAir() && level.getBlockState(front.south(5)).isAir(), "longer than five blocks");

        NukeThinManBlockEntity be = (NukeThinManBlockEntity) level.getBlockEntity(core);
        player.getInventory().setItem(0, billet(ModMaterials.PLUTONIUM239));
        player.getInventory().setItem(1, new ItemStack(ModItems.BOY_IGNITER.get()));
        NukeThinManMenu menu = new NukeThinManMenu(1, player.getInventory(), be);
        int hotbar = NukeThinManBlockEntity.SLOT_COUNT + 27;
        menu.quickMoveStack(player, hotbar);
        menu.quickMoveStack(player, hotbar + 1);
        check(be.getItem(1).is(ModItems.BOY_IGNITER.get()), "igniter did not go to its slot");
        check(ThinManCharge.pu240Share(be.getItem(2)) >= 0F, "billet did not go to a plutonium slot");
        check(!menu.getSlot(0).mayPlace(billet(ModMaterials.PLUTONIUM239)), "propellant slot accepts plutonium");
        be.clearContent();

        level.destroyBlock(front, false);
        helper.runAfterDelay(2, () -> {
            for (int i = 0; i < 5; i++) check(level.getBlockState(front.south(i)).isAir(), "cell " + i + " left behind");
            helper.succeed();
        });
    }

    /** Unloaded or incomplete: nothing happens. */
    @GameTest(template = "empty15x7x15", batch = "thin_man")
    public static void incompleteDoesNothing(GameTestHelper helper) {
        BlockPos pos = placeLoaded(helper, 0);
        ServerLevel level = helper.getLevel();
        ((NukeThinManBlockEntity) level.getBlockEntity(pos)).setItem(0, ItemStack.EMPTY);
        check(!detonatePart(level, pos, makePlayer(helper)), "incomplete bomb went off");
        check(level.getBlockState(pos).is(ModBlocks.NUKE_THIN_MAN.get()), "incomplete bomb vanished");
        ((NukeThinManBlockEntity) level.getBlockEntity(pos)).clearContent();
        level.removeBlock(pos, false);
        helper.succeed();
    }

    /** Detonators usually hit a part, not the core. */
    private static boolean detonatePart(ServerLevel level, BlockPos core, Player player) {
        BlockPos part = core.south(2);
        BlockState state = level.getBlockState(part);
        return ((IDetonatable) state.getBlock()).onDetonate(level, part, state, player);
    }

    @GameTest(template = "empty15x7x15", batch = "thin_man_full")
    public static void pureChargeDetonates(GameTestHelper helper) {
        BlockPos pos = placeLoaded(helper, 0);
        ServerLevel level = helper.getLevel();
        check(detonatePart(level, pos, makePlayer(helper)), "bomb did not go off");
        List<EntityNukeExplosionMK5> blasts = around(level, pos, EntityNukeExplosionMK5.class);
        int strength = blasts.isEmpty() ? 0 : blasts.get(0).strength;
        blasts.forEach(Entity::discard); // before it ticks: the arena should survive
        check(blasts.size() == 1, "expected one nuclear blast, got " + blasts.size());
        check(strength == ThinManCharge.fullRadius() * 2, "wrong yield: " + strength);
        check(level.getBlockState(pos).isAir() && level.getBlockState(pos.south(2)).isAir(), "bomb still there");
        helper.succeed();
    }

    @GameTest(template = "empty15x7x15", batch = "thin_man_fizzle")
    public static void dirtyChargeFizzles(GameTestHelper helper) {
        // until its chunk is entity ticking, fresh entities are hidden from lookups (seen on an overloaded server)
        BlockPos center = helper.absolutePos(new BlockPos(7, 3, 7));
        helper.startSequence()
                .thenWaitUntil(() -> check(helper.getLevel().isPositionEntityTicking(center), "chunk never became entity ticking"))
                .thenExecute(() -> detonateDirty(helper))
                .thenSucceed();
    }

    private static void detonateDirty(GameTestHelper helper) {
        BlockPos pos = placeLoaded(helper, 6);
        ServerLevel level = helper.getLevel();
        float before = rad(level, pos);
        check(detonatePart(level, pos, makePlayer(helper)), "bomb did not go off");

        float added = rad(level, pos) - before;
        List<EntityFalloutRain> rain = around(level, pos, EntityFalloutRain.class);
        int blasts = around(level, pos, EntityNukeExplosionMK5.class).size();
        // clean up before anything ticks, other tests run nearby
        rain.forEach(Entity::discard);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            ChunkRadiationManager.setRadiation(level, pos.getX() + x * 16, pos.getY(), pos.getZ() + z * 16, 0F);
        }
        check(blasts == 0, "fizzle must not start a full blast");
        check(rain.size() == 1, "expected fallout, got " + rain.size());
        check(added >= 200F, "too little radiation: " + added);
        check(level.getBlockState(pos).isAir() && level.getBlockState(pos.south(2)).isAir(), "bomb still there");
    }

    //? if < 1.21.1 {
    /** The advancement file loads and is granted to whoever is near. */
    @GameTest(template = "empty3x3x3", batch = "thin_man")
    public static void fizzleAdvancementExists(GameTestHelper helper) {
        var adv = helper.getLevel().getServer().getAdvancements().getAdvancement(
                ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, com.hbm_m.advancement.ModAdvancements.THIN_MAN_FIZZLE));
        check(adv != null, "advancement not loaded");
        helper.succeed();
    }
    //?}
}

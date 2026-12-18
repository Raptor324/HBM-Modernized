package com.hbm_m.test;

import java.util.List;

import com.hbm_m.api.bomb.IBomb;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.bomb.NukeThinManBlock;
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
        // Mostly a fizzle, but always a gamble: the odds themselves are drawn anew for every detonation
        float last = 0F;
        for (float s = 0F; s <= 1.0001F; s += 0.01F) {
            float c = ThinManCharge.fizzleChance(s);
            check(c > 0F && c < 1F, "average chance must never be 0 or 1, at " + s + ": " + c);
            check(c >= last, "average chance must not drop with the share, at " + s + ": " + c);
            last = c;
        }
        RandomSource random = RandomSource.create(1944L);
        expectOdds(ModMaterials.PLUTONIUM239, 37.5F, 25, 50, random);
        expectOdds(ModMaterials.PLUTONIUM, 13F, 1, 99, random);
        expectOdds(ModMaterials.PU_MIX, 10F, 1, 99, random);
        expectOdds(ModMaterials.PLUTONIUM240, 5F, 1, 99, random);

        float share = ThinManCharge.pu240Share(billet(ModMaterials.PLUTONIUM239));
        int fizzles = 0;
        for (int i = 0; i < 10000; i++) if (ThinManCharge.rollFizzle(share, random)) fizzles++;
        check(fizzles > 5900 && fizzles < 6600, "Pu-239 should fizzle about 62 % of the time, got " + fizzles + " of 10000");
        int duds = 0;
        for (int i = 0; i < 10000; i++) if (!ThinManCharge.rollFizzle(1F, random)) duds++;
        check(duds > 350 && duds < 700, "pure Pu-240 must still go off now and then, got " + duds + " of 10000");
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

    /** The outcome is a dice roll; the detonation tests pick it so they cannot be flaky. */
    private static boolean detonateAs(ServerLevel level, BlockPos core, Player player, boolean fizzle) {
        NukeThinManBlock block = (NukeThinManBlock) level.getBlockState(core).getBlock();
        return block.detonate(level, core, player, fizzle) == IBomb.BombReturnCode.DETONATED;
    }

    /**
     * Draws the odds many times: every value stays within {@code low..high} %, the draws reach
     * both ends of that range, and the average lands near {@code expected} percent.
     */
    private static void expectOdds(ModMaterials material, float expected, int low, int high, RandomSource random) {
        float share = ThinManCharge.pu240Share(billet(material));
        int min = 100, max = 0;
        long sum = 0;
        int draws = 100000;
        for (int i = 0; i < draws; i++) {
            int p = ThinManCharge.drawSuccessPercent(share, random);
            min = Math.min(min, p);
            max = Math.max(max, p);
            sum += p;
        }
        float average = sum / (float) draws;
        check(min >= low && max <= high, material + ": odds outside " + low + ".." + high + " %: " + min + ".." + max);
        check(min <= low + 1 && max >= high - 9, material + ": odds should span the whole range, got " + min + ".." + max);
        check(Math.abs(average - expected) < 1.5F, material + ": average success " + average + " %, expected about " + expected);
        float gui = 100F * (1F - ThinManCharge.fizzleChance(share));
        check(Math.abs(gui - average) < 1.5F, material + ": GUI shows " + gui + " % success, draws average " + average);
    }

    @GameTest(template = "empty15x7x15", batch = "thin_man_full")
    public static void pureChargeDetonates(GameTestHelper helper) {
        BlockPos pos = placeLoaded(helper, 0);
        ServerLevel level = helper.getLevel();
        check(detonateAs(level, pos, makePlayer(helper), false), "bomb did not go off");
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
        check(detonateAs(level, pos, makePlayer(helper), true), "bomb did not go off");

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
    /** Both outcomes have their own advancement, and both files load. */
    @GameTest(template = "empty3x3x3", batch = "thin_man")
    public static void outcomeAdvancementsExist(GameTestHelper helper) {
        var manager = helper.getLevel().getServer().getAdvancements();
        for (String id : new String[] { com.hbm_m.advancement.ModAdvancements.THIN_MAN_FIZZLE,
                com.hbm_m.advancement.ModAdvancements.THIN_MAN_JACKPOT }) {
            var adv = manager.getAdvancement(ResourceLocation.fromNamespaceAndPath(RefStrings.MODID, id));
            check(adv != null, "advancement not loaded: " + id);
        }
        helper.succeed();
    }
    //?}
}

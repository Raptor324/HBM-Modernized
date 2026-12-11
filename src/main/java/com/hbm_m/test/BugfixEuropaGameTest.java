package com.hbm_m.test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.bomb.BombMultiBlockEntity;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.mob.EntityMaskMan;
import com.hbm_m.entity.mob.EntityUFO;
import com.hbm_m.entity.projectile.EntityBulletBaseNT;
import com.hbm_m.inventory.fluid.WorldFluids;
import com.hbm_m.inventory.menu.BombMultiMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Merge damage repaired in FFA: multi purpose bomb, sounds, toxic waste, MaskMan and UFO projectiles. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class BugfixEuropaGameTest {

    private BugfixEuropaGameTest() {}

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

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void loadMultiBombByMenu(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerLevel level = helper.getLevel();
        level.setBlock(pos, ModBlocks.BOMB_MULTI.get().defaultBlockState(), Block.UPDATE_ALL);
        BombMultiBlockEntity be = (BombMultiBlockEntity) level.getBlockEntity(pos);
        Player player = makePlayer(helper);
        BombMultiMenu menu = (BombMultiMenu) be.createMenu(1, player.getInventory(), player);

        ItemStack[] load = {
                new ItemStack(Items.TNT), new ItemStack(Items.TNT), new ItemStack(Items.GUNPOWDER),
                new ItemStack(Items.TNT), new ItemStack(Items.TNT), new ItemStack(Items.GUNPOWDER) };

        for (int slot = 0; slot < load.length; slot++) {
            menu.setCarried(load[slot].copy());
            menu.clicked(slot, 0, ClickType.PICKUP, player);
            check(be.getItem(slot).is(load[slot].getItem()) && menu.getCarried().isEmpty(), "slot " + slot + " rejects its part");
            for (Direction side : Direction.values())
                check(!be.canPlaceItemThroughFace(slot, load[slot], side), "open to automation: slot " + slot);
        }
        check(be.isReady(), "fully loaded bomb is not ready");
        check(be.return2type() == 1 && be.return5type() == 1, "gunpowder modules not recognised");

        menu.quickMoveStack(player, 0);
        check(be.getItem(0).isEmpty() && !be.isReady(), "shift click does not unload the bomb");

        be.clearContent();
        level.removeBlock(pos, false);
        helper.succeed();
    }

    /** Every registered sound event needs an entry in sounds.json, otherwise it is silent. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void soundEventsHaveEntries(GameTestHelper helper) {
        Set<String> keys;
        try (InputStream in = BugfixEuropaGameTest.class.getResourceAsStream("/assets/hbm_m/sounds.json")) {
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            keys = json.keySet();
        } catch (Exception ex) {
            throw new GameTestAssertException("sounds.json not readable: " + ex);
        }
        List<String> missing = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.SOUND_EVENT.keySet())
            if (id.getNamespace().equals("hbm_m") && !keys.contains(id.getPath())) missing.add(id.getPath());
        check(missing.isEmpty(), "silent sounds: " + missing);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void toxicBlockIsLiquid(GameTestHelper helper) {
        var fluid = ModBlocks.TOXIC_BLOCK.get().defaultBlockState().getFluidState();
        check(fluid.is(WorldFluids.TOXIC.getSource()) && fluid.isSource(), "toxic_block is not the toxic fluid: " + fluid);
        check(WorldFluids.TOXIC.getSource().defaultFluidState().createLegacyBlock().is(ModBlocks.TOXIC_BLOCK.get()),
                "toxic fluid does not place toxic_block");
        check(BuiltInRegistries.BLOCK.getKey(ModBlocks.TOXIC_BLOCK.get()).getPath().equals("toxic_block"), "wrong id");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void maskManFiresOwnBullets(GameTestHelper helper) {
        EntityMaskMan boss = new EntityMaskMan(ModEntities.MASKMAN.get(), helper.getLevel());
        List<Entity> shots = shoot(helper, boss, target -> {
            boss.setTarget(target);
            for (int i = 0; i < 4; i++) boss.tick();
        });
        checkBullets(shots, boss);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void ufoFiresOwnBullets(GameTestHelper helper) {
        EntityUFO ufo = new EntityUFO(ModEntities.UFO.get(), helper.getLevel());
        for (String attack : new String[] { "laserAttack", "rocketAttack" }) {
            int[] id = new int[1];
            List<Entity> shots = shoot(helper, ufo, target -> {
                id[0] = target.getId();
                try {
                    Method method = EntityUFO.class.getDeclaredMethod(attack, Entity.class);
                    method.setAccessible(true);
                    method.invoke(ufo, target);
                } catch (ReflectiveOperationException ex) {
                    throw new GameTestAssertException(attack + ": " + ex);
                }
            });
            checkBullets(shots, ufo);
            check(!attack.equals("rocketAttack") || ((EntityBulletBaseNT) shots.get(0)).homingTarget == id[0],
                    "UFO rocket does not home in on its target");
        }
        helper.succeed();
    }

    /** Die fuenf Seeminen des Flugzeugtraegers; die Vorlage nannte sie noch naval_mine, das auf Forge zu Luft wird. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void aircraftCarrierHasNavalMines(GameTestHelper helper) {
        int mines = helper.getLevel().getStructureManager()
                .getOrCreate(ResourceLocation.fromNamespaceAndPath("hbm_m", "aircraft_carrier"))
                .filterBlocks(BlockPos.ZERO, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(),
                        ModBlocks.MINE_NAVAL.get()).size();
        check(mines == 5, "aircraft carrier must contain 5 naval mines, found " + mines);
        helper.succeed();
    }

    /** Minen und Gas kommen nur aus HbmWorldGen, nicht zusaetzlich aus dem Datapack. */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void minesAndGasAreNotPlacedTwice(GameTestHelper helper) {
        var placed = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        for (String name : new String[] { "mine_ap", "gas_flammable" })
            check(!placed.containsKey(ResourceLocation.fromNamespaceAndPath("hbm_m", name)), name + " is still a placed feature");
        helper.succeed();
    }

    /**
     * Verschmutzung kommt im Raster an: direkt, ueber den Rauchtank-Ueberlauf (Maschinen) und ueber
     * das Verbrennen eines Treibstoffs (FT_Polluting); die Ausbreitung haelt die Werte.
     */
    @GameTest(template = "empty3x3x3", batch = "bugfix_europa")
    public static void pollutionReachesGrid(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1)).offset(100_000, 0, 100_000);
        var types = com.hbm_m.inventory.fluid.trait.PollutionType.values();
        float[] before = new float[types.length];
        for (var t : types) before[t.ordinal()] = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, t);

        var soot = com.hbm_m.inventory.fluid.trait.PollutionType.SOOT;
        var poison = com.hbm_m.inventory.fluid.trait.PollutionType.POISON;
        var heavy = com.hbm_m.inventory.fluid.trait.PollutionType.HEAVYMETAL;
        com.hbm_m.handler.pollution.PollutionHandler.incrementPollution(level, pos, poison, 2F);
        // 50 mB Puffer, 3 Einheiten = 300 mB -> 250 mB Ueberlauf = 2.5 Schwermetall
        new com.hbm_m.blockentity.SmokeTankSet(50).pollute(level, pos, heavy, 3F);
        com.hbm_m.blockentity.SmokeTankSet tanks = new com.hbm_m.blockentity.SmokeTankSet(0);
        tanks.pollute(level, pos, com.hbm_m.inventory.fluid.ModFluids.DIESEL.getSource(),
                com.hbm_m.inventory.fluid.trait.FluidTrait.FluidReleaseType.BURN, 100F);

        float dPoison = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, poison) - before[poison.ordinal()];
        float dHeavy = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, heavy) - before[heavy.ordinal()];
        float dSoot = com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, soot) - before[soot.ordinal()];
        check(Math.abs(dPoison - 2F) < 0.01F, "poison not stored in grid: " + dPoison);
        check(Math.abs(dHeavy - 2.5F) < 0.01F, "smoke tank overflow not stored in grid: " + dHeavy);
        check(dSoot > 0F, "burning diesel produced no soot");

        com.hbm_m.handler.pollution.PollutionHandler.updateSystem(level);
        check(com.hbm_m.handler.pollution.PollutionHandler.getPollution(level, pos, heavy) > 0F, "grid lost heavy metal after spread tick");
        helper.succeed();
    }

    private static void checkBullets(List<Entity> shots, Entity shooter) {
        check(!shots.isEmpty(), shooter.getType() + " fired nothing");
        for (Entity shot : shots)
            check(shot instanceof EntityBulletBaseNT, shooter.getType() + " fired a placeholder: " + shot.getType());
    }

    /** Lets a mob attack a pig 12 blocks away and takes the new entities out of the world before they can tick. */
    private static List<Entity> shoot(GameTestHelper helper, LivingEntity mob, Consumer<LivingEntity> attack) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        mob.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        Pig target = new Pig(EntityType.PIG, level);
        target.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 12.5);

        AABB area = new AABB(pos).inflate(16);
        List<Entity> before = level.getEntities((Entity) null, area, e -> true);
        attack.accept(target);
        List<Entity> shots = new ArrayList<>(level.getEntities((Entity) null, area, e -> true));
        shots.removeAll(before);
        shots.forEach(Entity::discard);
        return shots;
    }
}

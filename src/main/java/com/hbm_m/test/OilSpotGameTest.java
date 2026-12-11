package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.world.feature.OilSpot;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** N2: Verseuchung durch den Frackingturm ({@link OilSpot}). */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class OilSpotGameTest {

    private OilSpotGameTest() {}

    /** Baut Stein + Boden + Pflanze auf, verseucht die Spalte und liefert {Boden, Pflanze}. */
    private static Block[] run(GameTestHelper h, BlockState ground, BlockState plant) {
        BlockPos base = h.absolutePos(new BlockPos(1, 1, 1));
        var level = h.getLevel();
        // Freie Sicht nach oben: Nachbartests koennen Bloecke ueber der Arena hinterlassen
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, base.getX(), base.getZ());
        for (int y = base.getY(); y < top; y++) {
            BlockPos p = new BlockPos(base.getX(), y, base.getZ());
            if (!level.getBlockState(p).isAir()) System.out.println("OILSPOT " + (y - base.getY()) + " " + level.getBlockState(p));
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        }
        level.setBlock(base, Blocks.OBSIDIAN.defaultBlockState(), 2);
        level.setBlock(base.above(), ground, 2);
        level.setBlock(base.above(2), plant, 18);
        System.out.println("OILSPOT h " + (level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, base.getX(), base.getZ()) - base.getY()) + " chunk " + level.hasChunk(base.getX() >> 4, base.getZ() >> 4));
        OilSpot.generateOilSpot(level, base.getX(), base.getZ(), 0, 1, false);
        Block[] out = { level.getBlockState(base.above()).getBlock(), level.getBlockState(base.above(2)).getBlock() };
        level.setBlock(base.above(2), Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), 18);
        return out;
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new GameTestAssertException(msg);
    }

    @GameTest(template = "empty3x3x3", batch = "oil_spot")
    public static void oilSpot_ground(GameTestHelper h) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (Block b : new Block[] { Blocks.GRASS_BLOCK, Blocks.DIRT }) {
            Block g = run(h, b.defaultBlockState(), air)[0];
            check(g == ModBlocks.DIRT_DEAD.get() || g == ModBlocks.DIRT_OILY.get(), b + " -> " + g);
        }
        Block g = run(h, Blocks.SAND.defaultBlockState(), air)[0];
        check(g == ModBlocks.SAND_DIRTY.get(), "Sand -> " + g);
        g = run(h, Blocks.RED_SAND.defaultBlockState(), air)[0];
        check(g == ModBlocks.SAND_DIRTY_RED.get(), "Roter Sand -> " + g);
        g = run(h, ModBlocks.ORE_OIL_SAND.get().defaultBlockState(), air)[0];
        check(g == ModBlocks.SAND_DIRTY.get(), "Oelsand -> " + g);
        g = run(h, Blocks.STONE.defaultBlockState(), air)[0];
        check(g == ModBlocks.STONE_CRACKED.get(), "Stein -> " + g);
        g = run(h, Blocks.GOLD_BLOCK.defaultBlockState(), air)[0];
        check(g == Blocks.GOLD_BLOCK, "Goldblock -> " + g);
        h.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "oil_spot")
    public static void oilSpot_plants(GameTestHelper h) {
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        Block[] r = run(h, grass, Blocks.POPPY.defaultBlockState());
        check(r[1] == ModBlocks.PLANT_DEAD_FLOWER.get(), "Mohn -> " + r[1]);
        check(r[0] == ModBlocks.DIRT_DEAD.get() || r[0] == ModBlocks.DIRT_OILY.get(), "Boden unter Mohn -> " + r[0]);
        r = run(h, grass, Blocks.OAK_SAPLING.defaultBlockState());
        check(r[1] == ModBlocks.PLANT_DEAD.get(), "Setzling -> " + r[1]);
        r = run(h, grass, Blocks.FERN.defaultBlockState());
        check(r[1] == Blocks.AIR || r[1] == ModBlocks.PLANT_DEAD_GRASS.get(), "Farn -> " + r[1]);
        r = run(h, grass, ModBlocks.PLANT_DEAD.get().defaultBlockState());
        check(r[1] == ModBlocks.PLANT_DEAD.get(), "Tote Pflanze -> " + r[1]);
        r = run(h, grass, ModBlocks.PLANT_FLOWER_CD0.get().defaultBlockState());
        check(r[1] == ModBlocks.PLANT_FLOWER_CD0.get(), "Senfweide -> " + r[1]);
        h.succeed();
    }
}

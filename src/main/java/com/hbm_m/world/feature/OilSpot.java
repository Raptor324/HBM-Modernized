package com.hbm_m.world.feature;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.generic.BlockDeadPlant;
import com.hbm_m.block.generic.NTMPlants;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TallGrassBlock;
//? if < 26.1 {
import net.minecraft.world.level.block.BushBlock;
//?} else {
/*import net.minecraft.world.level.block.VegetationBlock;
*///?}
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** 1:1 {@code com.hbm.world.feature.OilSpot}: Oelflecken und tote Pflanzen um den Frackingturm. */
public final class OilSpot {

    private OilSpot() {}

    /** Original {@code generateOilSpot}: {@code count} Spalten, normalverteilt mit Streuung {@code width}. */
    public static void generateOilSpot(Level level, int x, int z, int width, int count, boolean addWillows) {
        for (int i = 0; i < count; i++) {
            int rX = x + (int) (level.random.nextGaussian() * width);
            int rZ = z + (int) (level.random.nextGaussian() * width);
            contaminateColumn(level, rX, rZ, addWillows);
        }
    }

    /** Eine Spalte: von der Oberflaeche vier Bloecke abwaerts, bis ein Bodenblock verseucht ist. */
    public static void contaminateColumn(Level level, int rX, int rZ, boolean addWillows) {
        // Original getHeightValue: 0 in nicht geladenen Chunks (dort passiert nichts), laedt also keine Chunks nach
        if (!level.hasChunk(rX >> 4, rZ >> 4)) return;
        int rY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, rX, rZ);

        for (int y = rY; y > rY - 4; y--) {
            BlockPos pos = new BlockPos(rX, y, rZ);
            BlockState state = level.getBlockState(pos);
            Block ground = state.getBlock();

            /* don't affect mustard willows */
            if (ground == ModBlocks.PLANT_FLOWER_CD0.get() || ground == ModBlocks.PLANT_FLOWER_CD1.get()) continue;
            if (ground == ModBlocks.PLANT_TALL_CD2.get() || ground == ModBlocks.PLANT_TALL_CD3.get() || ground == ModBlocks.PLANT_TALL_CD4.get()) continue;

            // Wasserpflanzen gab es in 1.7.10 nicht
            if (!(ground instanceof BlockDeadPlant) && state.getFluidState().isEmpty()
                    && level.getBlockState(pos.below()).isRedstoneConductor(level, pos.below())) {
                Block dead = null;
                if (ground instanceof TallGrassBlock) {
                    // Das Original fragt fuer FERN die Metadaten des Blocks darueber ab, es entsteht also auch aus Farn totes Gras
                    dead = level.random.nextInt(10) == 0 ? ModBlocks.PLANT_DEAD_GRASS.get() : Blocks.AIR;
                } else if (ground instanceof FlowerBlock) {
                    dead = ModBlocks.PLANT_DEAD_FLOWER.get();
                } else if (ground instanceof DoublePlantBlock || ground instanceof NTMPlants.TallPlant) {
                    dead = ModBlocks.PLANT_DEAD_BIGFLOWER.get();
                } else if (isPlant(ground)) {
                    dead = ModBlocks.PLANT_DEAD.get();
                }
                if (dead != null) level.setBlock(pos, dead.defaultBlockState(), 3);
            }

            if (ground == Blocks.GRASS_BLOCK || ground == Blocks.DIRT || ground == Blocks.COARSE_DIRT || ground == Blocks.PODZOL) {
                level.setBlock(pos, (level.random.nextInt(10) == 0 ? ModBlocks.DIRT_OILY : ModBlocks.DIRT_DEAD).get().defaultBlockState(), 3);

                if (addWillows && level.random.nextInt(50) == 0) {
                    BlockState willow = ModBlocks.PLANT_FLOWER_CD0.get().defaultBlockState();
                    if (level.getBlockState(pos.above()).canBeReplaced() && willow.canSurvive(level, pos.above())) {
                        level.setBlock(pos.above(), willow, 3);
                    }
                }
                break;

            } else if (ground == Blocks.SAND || ground == Blocks.RED_SAND || ground == ModBlocks.ORE_OIL_SAND.get()) {
                level.setBlock(pos, (ground == Blocks.RED_SAND ? ModBlocks.SAND_DIRTY_RED : ModBlocks.SAND_DIRTY).get().defaultBlockState(), 3);
                break;

            } else if (ground == Blocks.STONE) {
                level.setBlock(pos, ModBlocks.STONE_CRACKED.get().defaultBlockState(), 3);
                break;

            } else if (ground instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.DISTANCE) == 7) {
                // Original Meta 8 ohne 4: Laub, das gerade zerfaellt
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                break;
            }
        }
    }

    /** Original {@code BlockBush} bzw. {@code IPlantable}. */
    private static boolean isPlant(Block block) {
        //? if < 26.1 {
        return block instanceof BushBlock || block instanceof SugarCaneBlock || block instanceof CactusBlock;
        //?} else {
        /*return block instanceof VegetationBlock || block instanceof SugarCaneBlock || block instanceof CactusBlock;
        *///?}
    }
}

package com.hbm_m.world.gen;

import com.hbm_m.saveddata.TomSaveData;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
//? if <26.1 {
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockColumnConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
//?}
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/**
 * 1.20 recreation of {@code ModEventHandlerImpact.modifyVillageGen} and {@code postImpactDecoration}.
 * Neither original event exists anymore:
 * <ul>
 *   <li>{@code BiomeEvent.GetVillageBlockID} -> {@link #VILLAGE} as a structure processor attached by
 *       {@code ImpactSinglePoolElementMixin} to all jigsaw pieces under {@code village/...}.</li>
 *   <li>{@code DecorateBiomeEvent.Decorate} -> {@link #allowDecoration} via {@code ImpactConfiguredFeatureMixin}
 *       (only during world generation, i.e., in a {@link WorldGenRegion}). The types TREE/BIG_SHROOM/GRASS/REED/
 *       FLOWERS/DEAD_BUSH/CACTUS/PUMPKIN/LILYPAD map in 1.20 to TREE, HUGE_*_MUSHROOM, RANDOM_PATCH, FLOWER, and
 *       BLOCK_COLUMN (cactus). The original rolls 1/9 per chunk and type - done identically here via world seed + chunk.</li>
 * </ul>
 */
public final class ImpactWorldGen {

    private ImpactWorldGen() { }

    // ───────────────────────────── modifyVillageGen ─────────────────────────────

    public static final StructureProcessor VILLAGE = new StructureProcessor() {

        @Override
        public StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos, StructureBlockInfo original, StructureBlockInfo current, StructurePlaceSettings settings) {
            if (current == null) return null;

            TomSaveData data = TomSaveData.getLastCachedOrNull();
            if (data == null || !data.impact) return current;

            BlockState replacement = villageReplacement(current.state(), settings.getRandom(current.pos()));
            if (replacement == null) return current;
            return new StructureBlockInfo(current.pos(), replacement, null);
        }

        @Override
        protected StructureProcessorType<?> getType() {
            // never serialized (attached for placement only)
            return StructureProcessorType.NOP;
        }
    };

    /** 1:1 {@code modifyVillageGen}; {@code null} = keep block. */
    public static BlockState villageReplacement(BlockState state, RandomSource rand) {
        Block b = state.getBlock();

        if (isWood(state) || isGlass(state) || b == Blocks.LADDER || b instanceof CropBlock ||
                b == Blocks.CHEST || b instanceof DoorBlock || isCloth(state) || b == Blocks.WATER || b == Blocks.SMOOTH_STONE_SLAB) {
            return Blocks.AIR.defaultBlockState();

        } else if (b == Blocks.COBBLESTONE || b == Blocks.STONE_BRICKS || b == Blocks.MOSSY_STONE_BRICKS || b == Blocks.CRACKED_STONE_BRICKS || b == Blocks.CHISELED_STONE_BRICKS) {
            if (rand.nextInt(3) == 1) {
                return Blocks.GRAVEL.defaultBlockState();
            }
        } else if (b == Blocks.SANDSTONE || b == Blocks.CHISELED_SANDSTONE || b == Blocks.CUT_SANDSTONE) {
            if (rand.nextInt(3) == 1) {
                return Blocks.SAND.defaultBlockState();
            }
        } else if (b == Blocks.FARMLAND) {
            return Blocks.DIRT.defaultBlockState();
        }
        return null;
    }

    /** {@code Material.wood}: in 1.20 wooden blocks = ignitable + bass instrument. */
    private static boolean isWood(BlockState state) {
        return state.ignitedByLava() && state.instrument() == NoteBlockInstrument.BASS;
    }

    /** {@code Material.glass}: Glas, Scheiben, Glowstone. */
    private static boolean isGlass(BlockState state) {
        return state.is(BlockTags.IMPERMEABLE) || state.is(Blocks.GLASS_PANE) || state.getBlock() instanceof net.minecraft.world.level.block.StainedGlassPaneBlock || state.is(Blocks.GLOWSTONE);
    }

    /** {@code Material.cloth}: wool and beds. */
    private static boolean isCloth(BlockState state) {
        return state.is(BlockTags.WOOL) || state.is(BlockTags.BEDS);
    }

    // ───────────────────────────── postImpactDecoration ─────────────────────────────

    //? if <26.1 {
    /** @return false = Dekoration verweigert ({@code Result.DENY}). */
    public static boolean allowDecoration(WorldGenLevel level, Feature<?> feature, FeatureConfiguration config, BlockPos pos, RandomSource random) {
        if (!(level instanceof WorldGenRegion)) return true; // worldgen only, not saplings/bonemeal
        if (!(feature == Feature.TREE || isBigShroom(feature) || feature == Feature.RANDOM_PATCH || feature == Feature.FLOWER
                || feature == Feature.NO_BONEMEAL_FLOWER || config instanceof BlockColumnConfiguration)) return true;

        TomSaveData data = TomSaveData.forWorld(level);
        if (data == null || !data.impact) return true;

        if (data.dust > 0 || data.fire > 0) {
            if (feature == Feature.TREE || isBigShroom(feature) || feature == Feature.RANDOM_PATCH || feature == Feature.FLOWER
                    || feature == Feature.NO_BONEMEAL_FLOWER || isCactus(config, random, pos)) {
                return false;
            }

        } else if (data.dust == 0 && data.fire == 0) {
            if (feature == Feature.TREE) return chunkRoll(level, pos, 1L);
            if (isBigShroom(feature)) return chunkRoll(level, pos, 2L);
            if (isCactus(config, random, pos)) return chunkRoll(level, pos, 3L);
            // GRASS/REED: Result.DEFAULT
        }
        return true;
    }

    private static boolean isBigShroom(Feature<?> feature) {
        return feature == Feature.HUGE_BROWN_MUSHROOM || feature == Feature.HUGE_RED_MUSHROOM;
    }

    private static boolean isCactus(FeatureConfiguration config, RandomSource random, BlockPos pos) {
        if (!(config instanceof BlockColumnConfiguration column)) return false;
        for (BlockColumnConfiguration.Layer layer : column.layers()) {
            // separate RNG so the worldgen random sequence remains untouched
            if (layer.state().getState(RandomSource.create(0L), pos).is(Blocks.CACTUS)) return true;
        }
        return false;
    }

    //?} else {
    /*// 26.x: Feature-Instanzen statt ConfiguredFeature; RANDOM_PATCH/FLOWER sind dort Platzierungen, keine Typen
    // mehr, und lassen sich nicht mehr erkennen (Gras/Blumen wachsen nach dem Einschlag weiter).
    public static boolean allowDecoration(WorldGenLevel level, net.minecraft.world.level.levelgen.feature.Feature feature, BlockPos pos, RandomSource random) {
        if (!(level instanceof WorldGenRegion)) return true;
        boolean tree = feature instanceof net.minecraft.world.level.levelgen.feature.TreeFeature;
        boolean shroom = feature instanceof net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
        boolean column = feature instanceof net.minecraft.world.level.levelgen.feature.BlockColumnFeature;
        if (!(tree || shroom || column)) return true;

        TomSaveData data = TomSaveData.forWorld(level);
        if (data == null || !data.impact) return true;

        boolean cactus = column && isCactus((net.minecraft.world.level.levelgen.feature.BlockColumnFeature) feature, level, pos);
        if (data.dust > 0 || data.fire > 0) {
            if (tree || shroom || cactus) return false;
        } else if (data.dust == 0 && data.fire == 0) {
            if (tree) return chunkRoll(level, pos, 1L);
            if (shroom) return chunkRoll(level, pos, 2L);
            if (cactus) return chunkRoll(level, pos, 3L);
        }
        return true;
    }

    private static boolean isCactus(net.minecraft.world.level.levelgen.feature.BlockColumnFeature column, WorldGenLevel level, BlockPos pos) {
        for (net.minecraft.world.level.levelgen.feature.BlockColumnFeature.Layer layer : column.layers()) {
            if (layer.state().value().getState(level, RandomSource.create(0L), pos).is(Blocks.CACTUS)) return true;
        }
        return false;
    }
    *///?}

    /** Original {@code world.rand.nextInt(9) == 0} once per chunk and decoration type. */
    private static boolean chunkRoll(WorldGenLevel level, BlockPos pos, long salt) {
        long cx = pos.getX() >> 4;
        long cz = pos.getZ() >> 4;
        java.util.Random rand = new java.util.Random(level.getSeed() ^ (cx * 341873128712L + cz * 132897987541L) ^ (salt * 0x5DEECE66DL));
        return rand.nextInt(9) == 0;
    }
}

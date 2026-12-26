package com.hbm_m.worldgen;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * Guard wrapper around another (usually {@code minecraft:jigsaw}) structure: after rotation,
 * the terrain under the whole footprint is sampled through the generator heightmaps and the
 * placement is rejected when any sample is under water / below sea level, or when the ground is
 * not flat enough.
 */
public class SafeSurfaceStructure extends Structure {

    private static final int DEFAULT_RADIUS = 30;
    private static final int DEFAULT_MAX_HEIGHT_DIFF = 5;
    private static final int SAMPLE_STEP = 6;
    private static final int APRON = 5;

    //? if < 1.21.1 {
    public static final Codec<SafeSurfaceStructure> CODEC = RecordCodecBuilder.create(instance -> instance.group(
    //?} else {
    /*public static final com.mojang.serialization.MapCodec<SafeSurfaceStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
    *///?}
            settingsCodec(instance),
            Structure.DIRECT_CODEC.fieldOf("delegate").forGetter(s -> s.delegate),
            Codec.INT.optionalFieldOf("check_radius", DEFAULT_RADIUS).forGetter(s -> s.radius),
            Codec.INT.optionalFieldOf("max_height_diff", DEFAULT_MAX_HEIGHT_DIFF).forGetter(s -> s.maxHeightDiff),
            Codec.intRange(0, 64).optionalFieldOf("foundation_depth", 0).forGetter(s -> s.foundationDepth)
    ).apply(instance, SafeSurfaceStructure::new));

    private final Structure delegate;
    private final int radius;
    private final int maxHeightDiff;
    private final int foundationDepth;

    public SafeSurfaceStructure(StructureSettings settings, Structure delegate, int radius, int maxHeightDiff, int foundationDepth) {
        super(settings);
        this.delegate = delegate;
        this.radius = radius;
        this.maxHeightDiff = maxHeightDiff;
        this.foundationDepth = foundationDepth;
    }

    @Override
    public StructureType<?> type() {
        return ModWorldGen.SAFE_SURFACE_TYPE.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        //? if >=26.1 {
        /*// [26.x] generate() verlangt zusaetzlich Holder und Dimension, aber nur fuers JFR-Profiling. Hier derselbe
        // Ablauf ohne Profiling; der neue Kontext setzt den Zufall wie generate() frisch auf.
        net.minecraft.world.level.levelgen.structure.StructureStart start = delegate.findValidGenerationPoint(
                new GenerationContext(context.registryAccess(), context.chunkGenerator(), context.biomeSource(),
                        context.climateSampler(), context.randomState(), context.structureTemplateManager(),
                        context.seed(), context.chunkPos(), context.heightAccessor(), context.validBiome()))
                .map(stub -> new net.minecraft.world.level.levelgen.structure.StructureStart(
                        delegate, context.chunkPos(), 0, stub.getPiecesBuilder().build()))
                .orElse(null);
        *///?} else {
        net.minecraft.world.level.levelgen.structure.StructureStart start = delegate.generate(
                context.registryAccess(), context.chunkGenerator(), context.biomeSource(), context.randomState(),
                context.structureTemplateManager(), context.seed(), context.chunkPos(), 0,
                context.heightAccessor(), context.validBiome());
        //?}
        if (start == null || !start.isValid()) {
            return Optional.empty();
        }
        // Use the physical pieces, without the padding added for terrain adaptation.
        var builder = new net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder();
        start.getPieces().forEach(builder::addPiece);
        BoundingBox box = builder.getBoundingBox();
        if (!(context.chunkGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource)) {
            int lowest = lowestDryGround(context, box);
            if (lowest == Integer.MIN_VALUE) return Optional.empty();
            if (foundationDepth > 0) {
                // Heightmaps return the first free block. Keep the top course flush on the downhill side.
                builder.offsetPiecesVertically(lowest - foundationDepth - box.minY());
                box = builder.getBoundingBox();
            }
        }
        var pos = new net.minecraft.core.BlockPos(box.getCenter().getX(), box.minY(), box.getCenter().getZ());
        return Optional.of(new GenerationStub(pos, com.mojang.datafixers.util.Either.right(builder)));
    }

    @Override
    public BoundingBox adjustBoundingBox(BoundingBox box) {
        BoundingBox bounds = super.adjustBoundingBox(box);
        // Include neighbouring chunks touched only by the slope.
        return foundationDepth > 0 ? bounds.inflatedBy(APRON) : bounds;
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                           RandomSource random, BoundingBox chunk, ChunkPos chunkPos, PiecesContainer pieces) {
        if (foundationDepth == 0) return;
        BoundingBox box = pieces.calculateBoundingBox();
        int grade = box.minY() + foundationDepth - 1;
        for (int x = Math.max(chunk.minX(), box.minX() - APRON); x <= Math.min(chunk.maxX(), box.maxX() + APRON); x++) {
            for (int z = Math.max(chunk.minZ(), box.minZ() - APRON); z <= Math.min(chunk.maxZ(), box.maxZ() + APRON); z++) {
                int dx = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
                int dz = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
                int distance = Math.max(dx, dz);
                if (distance == 0) continue;
                // Two blocks of run per rise. Only cut high ground, never raise the low side.
                int target = grade + (distance - 1) / 2;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                if (top <= target || top > grade + maxHeightDiff + 1) continue;
                BlockPos pos = new BlockPos(x, top, z);
                var cover = level.getBlockState(pos);
                boolean natural = true;
                for (int y = top; y >= target; y--) {
                    var state = level.getBlockState(new BlockPos(x, y, z));
                    if (!state.getFluidState().isEmpty() || state.hasBlockEntity()
                            || !(state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                            || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL)
                            || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE)
                            || state.is(Blocks.SNOW_BLOCK))) {
                        natural = false;
                        break;
                    }
                }
                if (!natural) continue;
                for (int y = top; y > target; y--) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(x, target, z), cover, 2);
            }
        }
    }

    private int lowestDryGround(GenerationContext context, BoundingBox box) {
        ChunkGenerator generator = context.chunkGenerator();
        int cx = context.chunkPos().getMinBlockX();
        int cz = context.chunkPos().getMinBlockZ();
        boolean useBox = foundationDepth > 0 || radius <= 0;
        int x0 = useBox ? box.minX() : cx - radius;
        int z0 = useBox ? box.minZ() : cz - radius;
        int x1 = useBox ? box.maxX() : cx + radius;
        int z1 = useBox ? box.maxZ() : cz + radius;
        int seaLevel = generator.getSeaLevel();

        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        // Include both far edges even when the footprint is not a multiple of the sample step.
        for (int dx = x0; dx < x1 + SAMPLE_STEP; dx += SAMPLE_STEP) {
            for (int dz = z0; dz < z1 + SAMPLE_STEP; dz += SAMPLE_STEP) {
                int x = Math.min(dx, x1);
                int z = Math.min(dz, z1);
                int floor = dryFloor(generator, x, z, context);
                if (floor <= seaLevel + (foundationDepth > 0 ? 0 : 1)) {
                    return Integer.MIN_VALUE;
                }
                min = Math.min(min, floor);
                max = Math.max(max, floor);
                if (max - min > maxHeightDiff) {
                    return Integer.MIN_VALUE;
                }
            }
        }
        // Inspect the immediately adjacent ground too. A dip between grid samples can
        // otherwise expose the foundation even on an apparently level site.
        if (foundationDepth > 0) {
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                int step = x < x0 || x > x1 ? 1 : z1 - z0 + 2;
                for (int z = z0 - 1; z <= z1 + 1; z += step) {
                    int floor = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                            context.heightAccessor(), context.randomState());
                    min = Math.min(min, floor);
                    max = Math.max(max, floor);
                    if (min <= seaLevel || max - min > maxHeightDiff) return Integer.MIN_VALUE;
                }
            }
        }
        return min;
    }

    /**
     * Shared dry-ground check over a rectangular footprint: samples corners and interior points via a single
     * {@link #dryFloor} column scan per point, rejecting any footprint that hits water or lies at/below sea level.
     */
    public static boolean isDryFootprint(GenerationContext context, int x0, int z0, int x1, int z1) {
        ChunkGenerator generator = context.chunkGenerator();
        int seaLevel = generator.getSeaLevel();
        int span = Math.max(x1 - x0, z1 - z0);
        int step = Math.max(8, (span + 2) / 3);
        for (int dx = x0; dx < x1 + step; dx += step) {
            int x = Math.min(dx, x1);
            for (int dz = z0; dz < z1 + step; dz += step) {
                int z = Math.min(dz, z1);
                if (dryFloor(generator, x, z, context) <= seaLevel) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Computes the dry ground surface height in a single {@code getBaseColumn} pass (equivalent to checking
     * {@code WORLD_SURFACE_WG == OCEAN_FLOOR_WG}), avoiding two separate NoiseChunk evaluations per sample.
     */
    public static int dryFloor(ChunkGenerator generator, int x, int z, GenerationContext context) {
        var col = generator.getBaseColumn(x, z, context.heightAccessor(), context.randomState());
        int minY = context.heightAccessor().getMinBuildHeight();
        for (int y = context.heightAccessor().getMaxBuildHeight() - 1; y >= minY; y--) {
            var state = col.getBlock(y);
            if (!state.isAir()) {
                return state.blocksMotion() ? y + 1 : Integer.MIN_VALUE;
            }
        }
        return Integer.MIN_VALUE;
    }

    public static StructureType<SafeSurfaceStructure> structureType() {
        return () -> CODEC;
    }
}

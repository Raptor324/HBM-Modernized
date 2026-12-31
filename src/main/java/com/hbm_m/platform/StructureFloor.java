package com.hbm_m.platform;

//? if neoforge && <26.1 {
/*import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

// Same sampling grid as NBTStructureGen. Share interpolation only within one vanilla cell.
public final class StructureFloor {
    private StructureFloor() {}
    private static final boolean VERIFY = Boolean.getBoolean("hbm.verifyFloor");

    public static int average(Structure.GenerationContext ctx, BoundingBox box, int step) {
        if (ctx.chunkGenerator().getClass() != NoiseBasedChunkGenerator.class
                || Boolean.getBoolean("hbm.disableFloorBatch")) return Integer.MIN_VALUE;
        var generator = (NoiseBasedChunkGenerator) ctx.chunkGenerator();
        if (!generator.generatorSettings().is(NoiseGeneratorSettings.OVERWORLD)) return Integer.MIN_VALUE;
        var settings = generator.generatorSettings().value();
        var grid = settings.noiseSettings().clampToHeightAccessor(ctx.heightAccessor());
        int width = grid.getCellWidth(), height = grid.getCellHeight();
        if (step >= width || width > 8 || grid.height() <= 0) return Integer.MIN_VALUE;
        int count = 0;
        long sum = 0;
        var opaque = Heightmap.Types.OCEAN_FLOOR_WG.isOpaque();
        for (int z0 = box.minZ(), zEnd; z0 <= box.maxZ(); z0 = zEnd) {
            int cz = Math.floorDiv(z0, width) * width;
            zEnd = z0 + ((cz + width - z0 + step - 1) / step) * step;
            for (int x0 = box.minX(), xEnd; x0 <= box.maxX(); x0 = xEnd) {
                int cx = Math.floorDiv(x0, width) * width;
                xEnd = x0 + ((cx + width - x0 + step - 1) / step) * step;
                long remaining = 0;
                for (int z = z0; z < zEnd && z <= box.maxZ(); z += step)
                    for (int x = x0; x < xEnd && x <= box.maxX(); x += step)
                        remaining |= 1L << ((z - cz) * width + x - cx);
                count += Long.bitCount(remaining);
                var noise = new NoiseChunk(1, ctx.randomState(), cx, cz, grid,
                        DensityFunctions.BeardifierMarker.INSTANCE, settings, generator.globalFluidPicker.get(), Blender.empty());
                noise.initializeForFirstCellX();
                noise.advanceCellX(0);
                for (int cell = grid.height() / height - 1; cell >= 0 && remaining != 0; cell--) {
                    noise.selectCellYZ(cell, 0);
                    for (int dy = height - 1; dy >= 0 && remaining != 0; dy--) {
                        int y = (Math.floorDiv(grid.minY(), height) + cell) * height + dy;
                        noise.updateForY(y, (double) dy / height);
                        for (long bits = remaining; bits != 0; bits &= bits - 1) {
                            int bit = Long.numberOfTrailingZeros(bits);
                            int dx = bit % width, dz = bit / width;
                            noise.updateForX(cx + dx, (double) dx / width);
                            noise.updateForZ(cz + dz, (double) dz / width);
                            var state = noise.getInterpolatedState();
                            if (opaque.test(state == null ? settings.defaultBlock() : state)) {
                                if (VERIFY && generator.getBaseHeight(cx + dx, cz + dz, Heightmap.Types.OCEAN_FLOOR_WG,
                                        ctx.heightAccessor(), ctx.randomState()) != y + 1)
                                    throw new IllegalStateException("NBT floor mismatch at " + (cx + dx) + "," + (cz + dz));
                                sum += y + 1;
                                remaining &= ~(1L << bit);
                            }
                        }
                    }
                }
                noise.stopInterpolation();
                sum += (long) Long.bitCount(remaining) * ctx.heightAccessor().getMinBuildHeight();
            }
        }
        return count == 0 ? 64 : (int) (sum / count);
    }
}
*///?}

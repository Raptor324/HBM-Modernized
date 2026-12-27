package com.hbm_m.worldimport.multiblock;

import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Matches a converted {@link IMultiblockController}'s 4 horizontal facings against the source
 * world's recorded cell cloud to pick the exact orientation without hard-coded per-machine flips.
 */
public final class MultiblockFootprintSolver {

    private static final Direction[] HORIZONTAL = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private MultiblockFootprintSolver() {}

    public static Direction solveFacing(
            MultiblockStructureHelper helper,
            BlockPos corePos,
            Direction fallbackFacing,
            @Nullable Collection<Long> sourceCells
    ) {
        if (helper == null || sourceCells == null || sourceCells.isEmpty()) {
            return fallbackFacing;
        }
        Set<Long> cellSet = sourceCells instanceof Set<Long> s ? s : new HashSet<>(sourceCells);
        Direction best = fallbackFacing;
        int bestScore = score(helper, corePos, fallbackFacing, cellSet);
        for (Direction candidate : HORIZONTAL) {
            if (candidate == fallbackFacing) continue;
            int sc = score(helper, corePos, candidate, cellSet);
            if (sc > bestScore) {
                bestScore = sc;
                best = candidate;
            }
        }
        return best;
    }

    public static @Nullable Direction solveFacingForBlockId(
            String blockId,
            BlockPos corePos,
            Direction fallbackFacing,
            @Nullable Collection<Long> sourceCells
    ) {
        ResourceLocation rl = ResourceLocation.tryParse(blockId);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return fallbackFacing;
        Block block = BuiltInRegistries.BLOCK.get(rl);
        if (!(block instanceof IMultiblockController controller)) return fallbackFacing;
        MultiblockStructureHelper helper = controller.getStructureHelper();
        return helper == null ? fallbackFacing : solveFacing(helper, corePos, fallbackFacing, sourceCells);
    }

    private static int score(MultiblockStructureHelper helper, BlockPos corePos, Direction facing, Set<Long> sourceCells) {
        List<BlockPos> parts = helper.getAllPartPositions(corePos, facing);
        int hits = 0;
        for (BlockPos p : parts) {
            if (sourceCells.contains(p.asLong())) hits++;
        }
        return hits;
    }
}

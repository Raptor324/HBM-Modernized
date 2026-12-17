package com.hbm_m.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;

/** Freie Fahrbahn hoch ueber den Aufbauten der Nachbartests, nach +Z ausgerichtet. */
final class TestTrack {

    private static final int HEIGHT = 40;
    private static final int HALF_WIDTH = 14;
    private static final int BEHIND = 14;
    private static final int AHEAD = 48;

    private TestTrack() {
    }

    /** Legt die Bahn an und liefert den Block, auf dem das Fahrzeug steht. */
    static BlockPos lay(GameTestHelper helper) {
        BlockPos start = helper.absolutePos(new BlockPos(1, 1, 1)).above(HEIGHT);
        build(helper.getLevel(), start, Blocks.STONE.defaultBlockState(), true);
        return start;
    }

    static void clear(GameTestHelper helper, BlockPos start) {
        build(helper.getLevel(), start, Blocks.AIR.defaultBlockState(), false);
    }

    private static void build(ServerLevel level, BlockPos start, BlockState state, boolean held) {
        BlockPos from = start.offset(-HALF_WIDTH, -1, -BEHIND);
        BlockPos to = start.offset(HALF_WIDTH, -1, AHEAD);
        for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) {
            for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) {
                level.getChunk(x, z);
                level.setChunkForced(x, z, held);
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }
}

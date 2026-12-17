package com.hbm_m.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Freie Fahrbahn fuer die Fahrzeugtests, nach +Z ausgerichtet.
 *
 * <p>Sie liegt absichtlich nicht am Testaufbau: Auf 1.20.1 ist die Testwelt normales Gelaende und der Aufbau
 * steckt tief im Fels, auf 26.x laufen die Tests nebeneinander statt in Gruppen. Deshalb bekommt jeder Test
 * einen eigenen Platz hoch ueber dem Boden und ausserhalb der Radarreichweite der anderen.
 */
final class TestTrack {

    /** Je Test eine eigene Nummer. */
    static final int TOPOL_DRIVE = 1;
    static final int TOPOL_LAUNCH = 2;
    static final int HELI = 3;
    static final int JET = 4;
    static final int NASAMS = 5;
    static final int COMMAND = 6;
    static final int DESERT = 7;

    /** Das Radar der Fahrzeuge reicht 12.000 Bloecke weit. */
    private static final int SPACING = 20_000;
    private static final int HEIGHT = 170;
    private static final int HALF_WIDTH = 20;
    private static final int BEHIND = 14;
    private static final int AHEAD = 48;
    /** So weit um die Bahn herum ticken Entitaeten, auch daneben und darueber. */
    private static final int HELD = 80;

    private TestTrack() {
    }

    /** Legt die Bahn an und liefert den Block, auf dem das Fahrzeug steht. */
    static BlockPos lay(GameTestHelper helper, int site) {
        BlockPos start = helper.absolutePos(new BlockPos(1, 1, 1)).offset(site * SPACING, 0, 0).atY(HEIGHT);
        hold(helper.getLevel(), start, true);
        fill(helper.getLevel(), start, Blocks.STONE.defaultBlockState());
        return start;
    }

    /** Fuer den Anfang jeder Sequenz: Frisch geladene Chunks ticken erst nach einer Weile. */
    static void awaitTicking(GameTestHelper helper, BlockPos start) {
        for (BlockPos pos : new BlockPos[] {start, start.south(AHEAD), start.east(40)}) {
            if (!helper.getLevel().isPositionEntityTicking(pos)) {
                throw new GameTestAssertException("Chunk tickt noch nicht: " + pos);
            }
        }
    }

    static void clear(GameTestHelper helper, BlockPos start) {
        fill(helper.getLevel(), start, Blocks.AIR.defaultBlockState());
        hold(helper.getLevel(), start, false);
    }

    private static void hold(ServerLevel level, BlockPos start, boolean held) {
        for (int x = (start.getX() - HELD) >> 4; x <= (start.getX() + HELD) >> 4; x++) {
            for (int z = (start.getZ() - HELD) >> 4; z <= (start.getZ() + HELD) >> 4; z++) {
                if (held) {
                    level.getChunk(x, z);
                }
                level.setChunkForced(x, z, held);
            }
        }
    }

    private static void fill(ServerLevel level, BlockPos start, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(start.offset(-HALF_WIDTH, -1, -BEHIND), start.offset(HALF_WIDTH, -1, AHEAD))) {
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
    }
}

package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachineBoilerBlock;
import com.hbm_m.blockentity.machines.MachineBoilerBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Heat Boiler burst (1.7.10 {@code TileEntityHeatBoiler.tryConvert}): a full steam tank clears the upper two layers
 * and the centre cell above the core, flags the core as exploded and leaves the lower ring as a wreck.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class BoilerBurstGameTest {

    private BoilerBurstGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    @GameTest(template = "empty15x7x15", batch = "boiler_burst", timeoutTicks = 100)
    public static void overpressureBurstsBoiler(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos coreRel = new BlockPos(7, 1, 7);
        BlockPos core = helper.absolutePos(coreRel);
        level.setBlock(core, ModBlocks.BOILER.get().defaultBlockState()
                .setValue(MachineBoilerBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        MachineBoilerBlockEntity boiler = (MachineBoilerBlockEntity) level.getBlockEntity(core);
        check(boiler != null, "Boiler BE missing");

        // Structure must exist before the burst: centre column up to y+3 and the top port
        check(!level.getBlockState(core.above(1)).isAir(), "centre y+1 missing before burst");
        check(!level.getBlockState(core.above(3)).isAir(), "top port y+3 missing before burst");

        // Overfill the steam tank: outputOps == 0 -> burst (canExplode)
        boiler.tanks[1].setFill(boiler.tanks[1].getMaxFill());

        helper.succeedWhen(() -> {
            check(boiler.hasExploded, "hasExploded not set");
            check(level.getBlockState(core).getValue(MachineBoilerBlock.EXPLODED),
                    "EXPLODED blockstate not set on core (renderer/drops depend on it)");
            check(level.getBlockState(core.above(1)).isAir(), "centre cell y+1 not cleared");
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 2; dy <= 3; dy++) {
                        BlockPos p = core.offset(dx, dy, dz);
                        check(level.getBlockState(p).isAir() || level.getBlockState(p).is(Blocks.AIR),
                                "upper cell not cleared at " + p.toShortString() + ": " + level.getBlockState(p));
                    }
                }
            }
            check(level.getBlockEntity(core) == boiler, "core BE must survive the burst");
        });
    }
}

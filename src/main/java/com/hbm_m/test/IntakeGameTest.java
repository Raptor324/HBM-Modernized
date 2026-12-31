package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachineIntakeBlock;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.blockentity.machines.MachineBatteryBlockEntity;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.blockentity.machines.MachineIntakeBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Air intake: only source of compressed air (and thus nitrogen) in Survival; air must arrive through the pipe. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class IntakeGameTest {

    private IntakeGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    @GameTest(template = "empty5x5x5", batch = "intake", timeoutTicks = 200)
    public static void airFromPartCell(GameTestHelper helper) {
        run(helper, new BlockPos(3, 1, 1), new BlockPos(4, 1, 1));
    }

    @GameTest(template = "empty5x5x5", batch = "intake", timeoutTicks = 200)
    public static void airFromCoreCell(GameTestHelper helper) {
        run(helper, new BlockPos(0, 1, 1), new BlockPos(0, 1, 0));
    }

    private static void run(GameTestHelper helper, BlockPos duct, BlockPos barrel) {
        var level = helper.getLevel();
        Fluid air = ModFluids.AIR.getSource();
        BlockPos core = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(core, ModBlocks.INTAKE.get().defaultBlockState()
                .setValue(MachineIntakeBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        check(level.getBlockEntity(core) instanceof MachineIntakeBlockEntity, "kein Lufteinlass");
        MachineIntakeBlockEntity intake = (MachineIntakeBlockEntity) level.getBlockEntity(core);

        level.setBlock(helper.absolutePos(barrel), ModBlocks.BARREL_STEEL.get().defaultBlockState(), Block.UPDATE_ALL);
        MachineFluidTankBlockEntity tank = (MachineFluidTankBlockEntity) level.getBlockEntity(helper.absolutePos(barrel));
        tank.getFluidTank().conform(air);

        level.setBlock(helper.absolutePos(duct), ModBlocks.FLUID_DUCT.get().defaultBlockState(), Block.UPDATE_ALL);
        ((FluidDuctBlockEntity) level.getBlockEntity(helper.absolutePos(duct))).setFluidType(air);

        helper.onEachTick(() -> intake.setEnergyStored(MachineIntakeBlockEntity.MAX_POWER));
        helper.succeedWhen(() -> check(tank.getFluidTank().getFill() >= 1_000,
                "Luft im Fass: " + tank.getFluidTank().getFill() + ", im Einlass: " + intake.compair.getFill()));
    }

    @GameTest(template = "empty5x5x5", batch = "intake", timeoutTicks = 200)
    public static void powerFromPartCell(GameTestHelper helper) {
        runPower(helper, new BlockPos(3, 1, 2), new BlockPos(4, 1, 2));
    }

    @GameTest(template = "empty5x5x5", batch = "intake", timeoutTicks = 200)
    public static void powerFromCoreCell(GameTestHelper helper) {
        runPower(helper, new BlockPos(0, 1, 1), new BlockPos(0, 1, 0));
    }

    private static void runPower(GameTestHelper helper, BlockPos wire, BlockPos battery) {
        var level = helper.getLevel();
        BlockPos core = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(core, ModBlocks.INTAKE.get().defaultBlockState()
                .setValue(MachineIntakeBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        check(level.getBlockEntity(core) instanceof MachineIntakeBlockEntity, "kein Lufteinlass");
        MachineIntakeBlockEntity intake = (MachineIntakeBlockEntity) level.getBlockEntity(core);

        helper.setBlock(wire, ModBlocks.WIRE_COATED.get());
        helper.setBlock(battery, ModBlocks.MACHINE_BATTERY.get());
        MachineBatteryBlockEntity bat = (MachineBatteryBlockEntity) level.getBlockEntity(helper.absolutePos(battery));
        check(bat != null, "Battery BE created");
        bat.modeOnNoSignal = 2; // OUTPUT
        bat.setEnergyStored(50_000L);

        helper.succeedWhen(() -> check(intake.getEnergyStored() >= MachineIntakeBlockEntity.MAX_POWER / 20
                        && intake.compair.getFill() >= MachineIntakeBlockEntity.TANK_CAPACITY,
                "Intake power=" + intake.getEnergyStored() + ", air=" + intake.compair.getFill()));
    }
}

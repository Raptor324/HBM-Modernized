package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.MachineBlastFurnaceBlock;
import com.hbm_m.block.machines.MachineFireboxBlock;
import com.hbm_m.block.machines.MachineIndustrialBoilerBlock;
import com.hbm_m.block.machines.MachineIntakeBlock;
import com.hbm_m.block.machines.MachineWoodBurnerBlock;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.blockentity.machines.MachineBlastFurnaceBlockEntity;
import com.hbm_m.blockentity.machines.MachineFireboxBlockEntity;
import com.hbm_m.blockentity.machines.MachineIndustrialBoilerBlockEntity;
import com.hbm_m.blockentity.machines.MachineIntakeBlockEntity;
import com.hbm_m.blockentity.machines.MachineWoodBurnerBlockEntity;
import com.hbm_m.blockentity.machines.UniversalMachinePartBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.multiblock.PartRole;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Full end-to-end steel smelting chain in the new Blast Furnace ({@code MachineBlastFurnace}):
 * Wood Burner generator (coal -> 100 HE/t) -> Wire -> Air Intake (powered via dummy cell) ->
 * Compressed Air duct -> Industrial Boiler (switched to AIR, heated from below by coal Firebox) ->
 * Hot Air Blast duct -> Machine Blast Furnace (coal fuel + 2 iron ingots + 1 sand) ->
 * boosted smelting (speed > 1.5x) producing 2 Steel Ingots + 1 Slag + Flue Gas.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class BlastFurnaceSteelChainGameTest {

    private BlastFurnaceSteelChainGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static void placeDuct(GameTestHelper helper, BlockPos rel, Fluid fluid) {
        BlockPos abs = helper.absolutePos(rel);
        helper.getLevel().setBlock(abs, ModBlocks.FLUID_DUCT.get().defaultBlockState(), Block.UPDATE_ALL);
        FluidDuctBlockEntity duct = (FluidDuctBlockEntity) helper.getLevel().getBlockEntity(abs);
        check(duct != null, "FluidDuct BE created at " + rel);
        duct.setFluidType(fluid);
    }

    @GameTest(template = "empty15x7x15", batch = "blast_furnace_chain", timeoutTicks = 600)
    public static void fullSteelSmeltingChainWithHotAirBlast(GameTestHelper helper) {
        var level = helper.getLevel();
        Fluid air = ModFluids.AIR.getSource();
        Fluid airblast = ModFluids.AIRBLAST.getSource();

        // Solid floor under the Blast Furnace 3x3 footprint so checkTilt() stays un-tilted
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(new BlockPos(11 + dx, 0, 7 + dz), Blocks.STONE);
            }
        }

        // 1. Electricity generator: Wood Burner core at (1, 1, 3), FACING=NORTH (2x2x2: x=1..2, y=1..2, z=3..4)
        //    Back energy output ports at (1, 1, 4) and (2, 1, 4) facing SOUTH (+Z).
        BlockPos burnerCore = helper.absolutePos(new BlockPos(1, 1, 3));
        level.setBlock(burnerCore, ModBlocks.WOOD_BURNER.get().defaultBlockState()
                .setValue(MachineWoodBurnerBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        MachineWoodBurnerBlockEntity burner = (MachineWoodBurnerBlockEntity) level.getBlockEntity(burnerCore);
        check(burner != null, "Wood Burner BE missing");
        burner.getInventory().setStackInSlot(0, new ItemStack(Items.COAL, 16));
        burner.setEnabled(true);

        // Wire connects Wood Burner back output (2, 1, 4) -> Air Intake dummy cell (2, 1, 6)
        helper.setBlock(new BlockPos(2, 1, 5), ModBlocks.WIRE_COATED.get());

        // 2. Air Intake core at (1, 1, 6), FACING=NORTH -> 2x2 cells: (1,1,6), (2,1,6), (1,1,7), (2,1,7)
        BlockPos intakeCore = helper.absolutePos(new BlockPos(1, 1, 6));
        level.setBlock(intakeCore, ModBlocks.INTAKE.get().defaultBlockState()
                .setValue(MachineIntakeBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        MachineIntakeBlockEntity intake = (MachineIntakeBlockEntity) level.getBlockEntity(intakeCore);
        check(intake != null, "Air Intake BE missing");

        // 3. Heat source: Firebox core at (6, 1, 7), 3x3x1 (x=5..7, y=1, z=6..8), loaded with coal
        BlockPos fireboxCore = helper.absolutePos(new BlockPos(6, 1, 7));
        level.setBlock(fireboxCore, ModBlocks.FIREBOX.get().defaultBlockState()
                .setValue(MachineFireboxBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        MachineFireboxBlockEntity firebox = (MachineFireboxBlockEntity) level.getBlockEntity(fireboxCore);
        check(firebox != null, "Firebox BE missing");
        firebox.getInventory().setStackInSlot(0, new ItemStack(Items.COAL, 16));

        // 4. Industrial Boiler directly above Firebox: core at (6, 2, 7), 3x5x3 (x=5..7, y=2..6, z=6..8)
        BlockPos boilerCore = helper.absolutePos(new BlockPos(6, 2, 7));
        level.setBlock(boilerCore, ModBlocks.INDUSTRIAL_BOILER.get().defaultBlockState()
                .setValue(MachineIndustrialBoilerBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        MachineIndustrialBoilerBlockEntity boiler = (MachineIndustrialBoilerBlockEntity) level.getBlockEntity(boilerCore);
        check(boiler != null, "Industrial Boiler BE missing");

        // Verify top port (0, 4, 0) has FLUID_CONNECTOR role (1.7.10 parity)
        UniversalMachinePartBlockEntity topPort = (UniversalMachinePartBlockEntity) level.getBlockEntity(
                helper.absolutePos(new BlockPos(6, 6, 7)));
        check(topPort != null && topPort.getPartRole() == PartRole.FLUID_CONNECTOR,
                "Industrial Boiler top port must be FLUID_CONNECTOR, got "
                        + (topPort == null ? "null" : topPort.getPartRole()));

        // Switch boiler input fluid to Compressed Air (same as Fluid Identifier click) -> outputs Hot Air Blast
        boiler.setInputFluid(air);
        check(boiler.tanks[1].getTankType() == airblast,
                "Boiler output tank should switch to AIRBLAST when input is AIR");

        // Connect Air Intake dummy cell (2, 1, 7) -> AIR ducts -> Industrial Boiler west port (5, 2, 7)
        placeDuct(helper, new BlockPos(3, 1, 7), air);
        placeDuct(helper, new BlockPos(4, 1, 7), air);
        placeDuct(helper, new BlockPos(4, 2, 7), air);

        // 5. New Blast Furnace: core at (11, 1, 7), 3x7x3 (x=10..12, y=1..7, z=6..8)
        BlockPos bfCore = helper.absolutePos(new BlockPos(11, 1, 7));
        level.setBlock(bfCore, ModBlocks.MACHINE_BLAST_FURNACE.get().defaultBlockState()
                .setValue(MachineBlastFurnaceBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        MachineBlastFurnaceBlockEntity bf = (MachineBlastFurnaceBlockEntity) level.getBlockEntity(bfCore);
        check(bf != null, "MachineBlastFurnace BE missing");

        // Connect Industrial Boiler east port (7, 2, 7) -> AIRBLAST ducts -> Blast Furnace west base port (10, 1, 7)
        placeDuct(helper, new BlockPos(8, 2, 7), airblast);
        placeDuct(helper, new BlockPos(8, 1, 7), airblast);
        placeDuct(helper, new BlockPos(9, 1, 7), airblast);

        // Load Blast Furnace: coal fuel + 2 iron ingots + 1 sand -> 2 steel ingots + 1 slag (800t base, ~160t at 5x boost)
        bf.getInventory().setStackInSlot(MachineBlastFurnaceBlockEntity.FUEL_SLOT, new ItemStack(Items.COAL, 16));
        bf.getInventory().setStackInSlot(MachineBlastFurnaceBlockEntity.INPUT_SLOT_FIRST, new ItemStack(Items.IRON_INGOT, 2));
        bf.getInventory().setStackInSlot(MachineBlastFurnaceBlockEntity.INPUT_SLOT_SECOND, new ItemStack(Items.SAND, 1));

        Item steelIngot = ModMaterialItems.item(ModMaterials.STEEL, MaterialShape.INGOT);
        boolean[] sawHotAirBoost = { false };
        helper.onEachTick(() -> {
            if (bf.getSpeed() > 1.5D && bf.getAirTank().getFill() > 0) {
                sawHotAirBoost[0] = true;
            }
        });

        helper.succeedWhen(() -> {
            ItemStack outSteel = bf.getInventory().getStackInSlot(MachineBlastFurnaceBlockEntity.OUTPUT_SLOT_FIRST);
            ItemStack outSlag = bf.getInventory().getStackInSlot(MachineBlastFurnaceBlockEntity.OUTPUT_SLOT_SECOND);
            check(sawHotAirBoost[0],
                    "Blast Furnace never received Hot Air Blast speed boost (burnerPower=" + burner.getEnergyStored()
                            + ", intakePower=" + intake.getEnergyStored()
                            + ", intakeAir=" + intake.compair.getFill()
                            + ", fireboxHeat=" + firebox.getHeatStored()
                            + ", boilerHeat=" + boiler.getHeat()
                            + ", boilerIn=" + boiler.tanks[0].getFill()
                            + ", boilerOut=" + boiler.tanks[1].getFill()
                            + ", bfAir=" + bf.getAirTank().getFill()
                            + ", bfSpeed=" + bf.getSpeed() + ")");
            check(outSteel.is(steelIngot) && outSteel.getCount() >= 2,
                    "Expected >=2 steel ingots, got " + outSteel + " (progress=" + bf.getProgress()
                            + ", fuel=" + bf.getFuel() + ", bfAir=" + bf.getAirTank().getFill() + ")");
            check(!outSlag.isEmpty() && outSlag.getCount() >= 1,
                    "Expected >=1 slag in secondary output, got " + outSlag);
            check(bf.getFlueTank().getFill() > 0,
                    "Expected flue gas in Blast Furnace tank, got " + bf.getFlueTank().getFill());
        });
    }
}

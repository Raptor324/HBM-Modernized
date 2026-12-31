package com.hbm_m.test;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.api.fluids.VanillaFluidEquivalence;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.blockentity.machines.MachineBatteryBlockEntity;
import com.hbm_m.blockentity.machines.MachineCrystallizerBlockEntity;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.industrial.ItemMachineUpgrade;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Full-cycle GameTests for Ore Acidizer ({@link MachineCrystallizerBlockEntity}):
 * <ul>
 *   <li>Wire energy delivery into a corner port + fluid duct peroxide delivery + full ore crystallization cycle.</li>
 *   <li>Fluid identifier switching, canister/bucket filling via slot 3 -> slot 4, {@code IFluidCopiable},
 *       and {@code IUpgradeInfoProvider} parity.</li>
 * </ul>
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class CrystallizerGameTest {

    private CrystallizerGameTest() {}

    private static void check(boolean cond, String msg) {
        if (!cond) throw new GameTestAssertException(msg);
    }

    private static MachineCrystallizerBlockEntity placeCrystallizer(GameTestHelper h, BlockPos rel) {
        h.setBlock(rel, ModBlocks.CRYSTALLIZER.get());
        BlockEntity be = h.getLevel().getBlockEntity(h.absolutePos(rel));
        check(be instanceof MachineCrystallizerBlockEntity, "Crystallizer BE missing at " + rel);
        return (MachineCrystallizerBlockEntity) be;
    }

    /**
     * Full end-to-end cycle:
     * 1) Power flows from a discharging battery through coated wire into corner port (8,1,8).
     * 2) Peroxide flows from a steel barrel through a fluid duct into corner port (6,1,6).
     * 3) Iron ore in slot 0 (accelerated with Overdrive III) is processed into Iron Crystal in slot 2,
     *    consuming 500 mB peroxide and energy.
     */
    @GameTest(template = "empty15x7x15", batch = "crystallizer", timeoutTicks = 220)
    public static void fullCycleIronOreWireAndPipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos core = new BlockPos(7, 1, 7);
        MachineCrystallizerBlockEntity crys = placeCrystallizer(h, core);

        // Power line attached to corner port (8,1,8) -> wire at (9,1,8) -> discharging lithium battery at (10,1,8)
        // (Lithium battery provides 50M/600 = 83,333 HE/t, easily feeding Overdrive III's 7,000 HE/t)
        h.setBlock(new BlockPos(9, 1, 8), ModBlocks.WIRE_COATED.get());
        h.setBlock(new BlockPos(10, 1, 8), ModBlocks.MACHINE_BATTERY_LITHIUM.get());
        MachineBatteryBlockEntity bat = (MachineBatteryBlockEntity) level.getBlockEntity(h.absolutePos(new BlockPos(10, 1, 8)));
        check(bat != null, "Battery BE missing");
        bat.modeOnNoSignal = 2; // output
        bat.setEnergyStored(5_000_000L);

        // Fluid line attached to corner port (6,1,6) -> duct at (5,1,6) -> outputting steel barrel at (4,1,6)
        h.setBlock(new BlockPos(5, 1, 6), ModBlocks.FLUID_DUCT.get());
        FluidDuctBlockEntity duct = (FluidDuctBlockEntity) level.getBlockEntity(h.absolutePos(new BlockPos(5, 1, 6)));
        check(duct != null, "Fluid duct BE missing");
        Fluid peroxide = ModFluids.PEROXIDE.getSource();
        duct.setFluidType(peroxide);

        h.setBlock(new BlockPos(4, 1, 6), ModBlocks.BARREL_STEEL.get());
        MachineFluidTankBlockEntity barrel = (MachineFluidTankBlockEntity) level.getBlockEntity(h.absolutePos(new BlockPos(4, 1, 6)));
        check(barrel != null, "Steel barrel BE missing");
        barrel.getFluidTank().conform(peroxide);
        barrel.getFluidTank().setFill(2000);
        barrel.setMode((short) 2); // output

        // Input: 1x Iron Ore + Overdrive III (7 cycles/tick -> ~86 ticks for 600-tick recipe)
        crys.getInventory().setStackInSlot(0, new ItemStack(Items.IRON_ORE, 1));
        crys.getInventory().setStackInSlot(5, new ItemStack(ModItems.UPGRADE_OVERDRIVE_3.get(), 1));

        Item expectedCrystal = ModMaterialItems.item(ModMaterials.IRON, MaterialShape.CRYSTAL);

        // Early check: wire delivered energy and duct delivered peroxide, machine is running
        h.runAtTickTime(40, () -> {
            check(crys.getEnergyStored() > 0,
                    "Crystallizer did not receive power through wire (energy=" + crys.getEnergyStored()
                            + ", battery=" + bat.getEnergyStored() + ")");
            check(crys.getTank().getFill() >= 500,
                    "Crystallizer did not receive peroxide through duct (fill=" + crys.getTank().getFill() + ")");
            check(crys.isOn(), "Crystallizer should be running with iron ore, peroxide, and wire power");
        });

        // Completion check: crystal produced, input consumed, 500 mB peroxide consumed
        h.runAtTickTime(180, () -> {
            ItemStack out = crys.getInventory().getStackInSlot(2);
            check(!out.isEmpty() && out.getItem() == expectedCrystal && out.getCount() == 1,
                    "Expected 1x crystal_iron in output slot 2, got " + out
                            + " (energy=" + crys.getEnergyStored() + ", fill=" + crys.getTank().getFill()
                            + ", progress=" + crys.getContainerData().get(0) + "/" + crys.getDuration() + ")");
            check(crys.getInventory().getStackInSlot(0).isEmpty(),
                    "Expected input slot 0 to be consumed, got " + crys.getInventory().getStackInSlot(0));
            check(crys.getTank().getFill() == 1500,
                    "Expected 1500 mB peroxide remaining (2000 - 500), got " + crys.getTank().getFill());
            h.succeed();
        });
    }

    /**
     * Verifies default peroxide tank type, Fluid Identifier switching, bucket filling via slots 3->4,
     * IFluidCopiable copy/paste, and IUpgradeInfoProvider tooltips.
     */
    @GameTest(template = "empty15x7x15", batch = "crystallizer", timeoutTicks = 80)
    public static void fluidIdBucketFillAndParityInterfaces(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos core = new BlockPos(7, 1, 7);
        MachineCrystallizerBlockEntity crys = placeCrystallizer(h, core);

        // Default tank type is PEROXIDE (0 / 8000 mB)
        check(VanillaFluidEquivalence.sameSubstance(crys.getTank().getTankType(), ModFluids.PEROXIDE.getSource()),
                "Default tank type must be PEROXIDE, got " + crys.getTank().getTankType());
        check(crys.getTank().getMaxFill() == 8000, "Tank capacity must be 8000 mB");

        // IUpgradeInfoProvider parity
        check(crys.canProvideInfo(ItemMachineUpgrade.UpgradeType.SPEED, 1, false), "Must support SPEED upgrade info");
        check(crys.canProvideInfo(ItemMachineUpgrade.UpgradeType.EFFECT, 1, false), "Must support EFFECT upgrade info");
        check(crys.canProvideInfo(ItemMachineUpgrade.UpgradeType.OVERDRIVE, 1, false), "Must support OVERDRIVE upgrade info");
        List<Component> info = new ArrayList<>();
        crys.provideInfo(ItemMachineUpgrade.UpgradeType.SPEED, 2, info, false);
        check(info.size() >= 3, "Expected label + delay + consumption lines in upgrade info");

        // Switch tank type to WATER via Fluid Identifier in slot 7 and fill via water bucket in slot 3
        ItemStack waterId = new ItemStack(ModItems.FLUID_IDENTIFIER.get());
        FluidIdentifierItem.setType(waterId, ModFluids.WATER.getSource(), true);
        crys.getInventory().setStackInSlot(7, waterId);
        crys.getInventory().setStackInSlot(3, new ItemStack(Items.WATER_BUCKET));

        h.runAtTickTime(20, () -> {
            check(VanillaFluidEquivalence.sameSubstance(crys.getTank().getTankType(), ModFluids.WATER.getSource()),
                    "Tank did not switch to WATER via Fluid ID, got " + crys.getTank().getTankType());
            check(crys.getTank().getFill() == 1000,
                    "Expected 1000 mB water from bucket in slot 3, got " + crys.getTank().getFill());
            check(crys.getInventory().getStackInSlot(4).is(Items.BUCKET),
                    "Expected empty bucket in slot 4, got " + crys.getInventory().getStackInSlot(4));

            // IFluidCopiable: copy WATER, switch back to PEROXIDE via identifier, then paste WATER
            CompoundTag copied = crys.getSettings(level, h.absolutePos(core));
            check(copied.contains("fluids"), "IFluidCopiable.getSettings should record fluids");
            crys.getInventory().setStackInSlot(7, ItemStack.EMPTY);
            crys.getTank().setTankType(ModFluids.PEROXIDE.getSource());
            crys.pasteSettings(copied, 0, level, null, h.absolutePos(core));
            check(VanillaFluidEquivalence.sameSubstance(crys.getTank().getTankType(), ModFluids.WATER.getSource()),
                    "IFluidCopiable.pasteSettings did not restore WATER");
            h.succeed();
        });
    }
}

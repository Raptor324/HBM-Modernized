package com.hbm_m.test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

import com.hbm_m.api.fluids.*;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.machines.*;
import com.hbm_m.blockentity.machines.fusion.FusionPlasmaForgeBlockEntity;
import com.hbm_m.inventory.fluid.FluidType;
import com.hbm_m.recipe.PrecAssRecipe;
import com.hbm_m.inventory.fluid.tank.FluidTank;
import com.hbm_m.inventory.fluid.trait.FT_Coolable;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.platform.BlockHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.hbm_m.inventory.fluid.ModFluids.*;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** Real server ticks drive the network. Only initial inventories and product buffers are seeded. */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class MachineFluidNetworkGameTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new GameTestAssertException(message);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("hbm_m", path);
    }

    private static BlockEntity place(ServerLevel world, BlockPos pos, Block block) {
        check(world.isEmptyBlock(pos), "Occupied " + pos + " by " + world.getBlockState(pos));
        var state = block.defaultBlockState();
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) state = state.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        world.setBlock(pos, state, Block.UPDATE_ALL);
        var be = world.getBlockEntity(pos);
        check(be != null, "Missing BE for " + block + " at " + pos);
        return be;
    }

    private static MachineFluidTankBlockEntity barrel(ServerLevel world, BlockPos pos, Fluid type, int mode, int amount) {
        var b = (MachineFluidTankBlockEntity) place(world, pos, ModBlocks.BARREL_STEEL.get());
        b.getFluidTank().conform(type);
        b.getFluidTank().setFill(amount);
        b.setMode((short) mode);
        check(b.getFluidTank().getFill() == amount, "Could not seed barrel " + amount);
        return b;
    }

    private static FluidDuctBlockEntity duct(ServerLevel world, BlockPos pos, Fluid type) {
        var d = (FluidDuctBlockEntity) place(world, pos, ModBlocks.FLUID_DUCT.get());
        d.setFluidType(type);
        return d;
    }

    // Recreate the BE at the same position, including capability invalidation and ticker rebinding.
    private static BlockEntity reload(ServerLevel world, BlockPos pos) {
        return reload(world, pos, false);
    }

    /**
     * Normal runs also exercise the binary codec. For a two-process check, set HBM_FLUID_TEST_WRITE
     * to a fresh directory in the first server and HBM_FLUID_TEST_READ to that directory in the second.
     * Only the single checkpoint per machine participates, independent of batch order and world position.
     */
    private static CompoundTag snapshot(BlockEntity old, boolean checkpoint) {
        String read = checkpoint ? System.getenv("HBM_FLUID_TEST_READ") : null;
        String write = checkpoint ? System.getenv("HBM_FLUID_TEST_WRITE") : null;
        check(read == null || write == null, "Select either snapshot write or read");
        String name = BuiltInRegistries.BLOCK.getKey(old.getBlockState().getBlock()).getPath() + ".nbt";
        try {
            byte[] data;
            if (read != null) {
                data = Files.readAllBytes(Path.of(read, name));
                System.out.println("Fluid GameTest restoring " + name);
            } else {
                var out = new ByteArrayOutputStream();
                NbtIo.writeCompressed(BlockHooks.saveWithoutMetadata(old), out);
                data = out.toByteArray();
                if (write != null) {
                    Files.createDirectories(Path.of(write));
                    Files.write(Path.of(write, name), data, StandardOpenOption.CREATE_NEW);
                }
            }
            try (var in = new ByteArrayInputStream(data)) {
                //? if < 1.21.1 {
                return NbtIo.readCompressed(in);
                //?} else {
                /*return NbtIo.readCompressed(in, net.minecraft.nbt.NbtAccounter.create(8L * 1024 * 1024));
                *///?}
            }
        } catch (IOException e) {
            throw new GameTestAssertException("Snapshot " + name + " " + e);
        }
    }

    private static BlockEntity reload(ServerLevel world, BlockPos pos, boolean checkpoint) {
        var old = world.getBlockEntity(pos);
        var tag = snapshot(old, checkpoint);
        var next = old.getType().create(pos, world.getBlockState(pos));
        check(next != null && next != old, "Could not recreate " + pos);
        world.removeBlockEntity(pos);
        BlockHooks.loadCustomOnly(next, tag, world.registryAccess());
        world.setBlockEntity(next);
        check(old.isRemoved() && world.getBlockEntity(pos) == next, "BE replacement failed at " + pos);
        return next;
    }

    private static void identifier(BaseMachineBlockEntity machine, int slot, Fluid type) {
        var stack = new ItemStack(ModItems.FLUID_IDENTIFIER.get());
        FluidIdentifierItem.setType(stack, type, true);
        machine.getInventory().setStackInSlot(slot, stack);
    }

    private static void select(BlockEntity be, String recipe) {
        var key = id(recipe);
        if (be instanceof MachineAdvancedAssemblerBlockEntity m) m.setSelectedRecipe(key);
        else if (be instanceof MachineChemicalFactoryBlockEntity m) m.setSelectedRecipe(0, key);
        else if (be instanceof MachineAssemblyFactoryBlockEntity m) m.setSelectedRecipe(0, key);
        else if (be instanceof MachineChemicalPlantBlockEntity m) m.setSelectedRecipe(key);
        else if (be instanceof MachinePUREXBlockEntity m) m.setSelectedRecipe(key);
        else if (be instanceof MachineRockMillBlockEntity m) m.setSelectedRecipe(key);
        else if (be instanceof MachineSuperComputerBlockEntity m) m.setSelectedRecipe(key);
        else if (be instanceof FusionPlasmaForgeBlockEntity m) m.setSelectedRecipeId(key);
        else throw new GameTestAssertException("Missing selector " + recipe);
    }

    private static ResourceLocation selected(BlockEntity be) {
        if (be instanceof MachineAdvancedAssemblerBlockEntity m) return m.getSelectedRecipeId();
        if (be instanceof MachineChemicalFactoryBlockEntity m) return m.getSelectedRecipeId(0);
        if (be instanceof MachineAssemblyFactoryBlockEntity m) return m.getSelectedRecipeId(0);
        if (be instanceof MachineChemicalPlantBlockEntity m) return m.getSelectedRecipeId();
        if (be instanceof MachinePUREXBlockEntity m) return m.getSelectedRecipeId();
        if (be instanceof MachineRockMillBlockEntity m) return m.getSelectedRecipeId();
        if (be instanceof MachineSuperComputerBlockEntity m) return m.getSelectedRecipeId();
        if (be instanceof FusionPlasmaForgeBlockEntity m) return m.getSelectedRecipeId();
        return null;
    }

    private record Port(BlockPos pipe, Direction outward) {
        BlockPos end() { return pipe.relative(outward); }
    }

    // Positions from the respective getConPos / getPorts in the 1.7.10 machines.
    private static Port port(ServerLevel world, BlockEntity be, Fluid type) {
        BlockPos c = be.getBlockPos();
        if (be instanceof MachinePUREXBlockEntity) return new Port(c.east(3), Direction.EAST);
        if (be instanceof MachinePrecAssBlockEntity || be instanceof MachineLargeTurbineBlockEntity
                || be instanceof MachineCombinationOvenBlockEntity || be instanceof MachineFireboxBaseBlockEntity)
            return new Port(c.east(2), Direction.EAST);
        if (be instanceof MachineRockMillBlockEntity) return new Port(c.east(3).south(), Direction.EAST);
        if (be instanceof MachineSuperComputerBlockEntity) return new Port(c.north(5).east(2), Direction.EAST);
        if (be instanceof FusionPlasmaForgeBlockEntity) return new Port(c.north(6), Direction.NORTH);
        if (be instanceof MachineSolidifierBlockEntity) return new Port(c.above().east(2), Direction.EAST);
        if (be instanceof MachineChemicalFactoryBlockEntity || be instanceof MachineAssemblyFactoryBlockEntity)
            return new Port(c.north().east(3), Direction.EAST);
        if (be instanceof MachineMixerBlockEntity || be instanceof MachineCoreInjectorBlockEntity
                || be instanceof MachineGasCentBlockEntity || be instanceof MachineSteamTurbineBlockEntity)
            return new Port(c.east(), Direction.EAST);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-5, 0, -5), c.offset(5, 4, 5))) {
            if (!(world.getBlockEntity(p) instanceof UniversalMachinePartBlockEntity part)
                    || !c.equals(part.getControllerPos())) continue;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                var out = new Port(p.relative(side).immutable(), side);
                if (part.canConnect(type, side) && world.isEmptyBlock(out.pipe) && world.isEmptyBlock(out.end())) return out;
            }
        }
        throw new GameTestAssertException("No exposed fluid part for " + be.getBlockState());
    }

    private static FluidTank input(BlockEntity be) {
        return ((IFluidStandardReceiverMK2) be).getReceivingTanks()[0];
    }

    private static FluidTank output(BlockEntity be) {
        return ((IFluidStandardSenderMK2) be).getSendingTanks()[0];
    }

    private static int received(BlockEntity be) {
        int n = input(be).getFill();
        if (be instanceof MachineGasCentBlockEntity gas) n += gas.getInputTank().getFill();
        return n;
    }

    private static final int DOSE = 127;

    private static PrecAssRecipe precisionRecipe(Fluid in, Fluid out, int amount) {
        return new PrecAssRecipe(id("test/precision"), List.of(),
                List.of(new PrecAssRecipe.FluidIngredient(HbmFluidRegistry.getFluidLocation(in), amount)), List.of(),
                List.of(new PrecAssRecipe.FluidIngredient(HbmFluidRegistry.getFluidLocation(out), amount)), 20, 100, null, null);
    }

    private static void exercise(GameTestHelper h, Block block, String recipe, Fluid feed, Fluid product,
                                 String second, Fluid replacement) {
        var world = h.getLevel();
        var c = h.absolutePos(new BlockPos(7, 1, block == ModBlocks.MACHINE_SUPERCOMPUTER.get() ? 11 : block == ModBlocks.MACHINE_CHUNGUS.get() ? 4 : 7));
        var be = place(world, c, block);
        boolean turbine = feed == STEAM.getSource();
        if (recipe != null) {
            select(be, recipe);
            check(same(input(be), feed) && input(be).isEmpty(), "Recipe did not configure input before first tick " + describe(input(be)));
            if (product != null) check(same(output(be), product), "Late output selection " + describe(output(be)));
        }
        if (be instanceof MachineMixerBlockEntity mixer) identifier(mixer, MachineMixerBlockEntity.SLOT_FLUID_ID, product);
        if (be instanceof MachineSolidifierBlockEntity solid) identifier(solid, MachineSolidifierBlockEntity.SLOT_FLUID_ID, feed);
        // Fluid precision recipes are gated by the 528 pack. Exercise the installed ports in either configuration.
        if (be instanceof MachinePrecAssBlockEntity precision) {
            precision.assemblerModule.setupTanks(precisionRecipe(feed, product, 500));
        }
        if (be instanceof MachineCombinationOvenBlockEntity) output(be).conform(product);
        int dose = be instanceof MachineIndustrialTurbineBlockEntity ? 527 : DOSE;
        h.runAtTickTime(10, () -> {
            Fluid actualFeed = be instanceof MachineMixerBlockEntity ? input(be).getTankType() : feed;
            if (actualFeed != null) {
                check(FluidTank.isFluidTypeExplicitlySet(actualFeed) && same(input(be), actualFeed),
                        "Input " + describe(input(be)) + " expected " + actualFeed + " recipe=" + selected(be));
            }
            if (product != null) {
                check(same(output(be), product), "Output " + describe(output(be)) + " expected " + product);
                output(be).setFill(turbine ? output(be).getMaxFill() : DOSE);
            }
            var line = port(world, be, actualFeed != null ? actualFeed : product);
            if (actualFeed == null) {
                check(!(be instanceof IFluidStandardReceiverMK2), "Sender exposes a receiver");
                drain(h, c, line, product, Math.min(DOSE, output(be).getMaxFill()), true);
                return;
            }
            var pipe = duct(world, line.pipe, actualFeed);
            var src = barrel(world, line.end(), actualFeed, 2, dose);
            h.runAtTickTime(50, () -> {
                check(received(be) == dose && src.getFluidTank().isEmpty(),
                        "Intake " + describe(input(be)) + " received=" + received(be) + " source=" + src.getFluidTank().getFill()
                                + " network=" + pipe.getNetworkSize() + " at " + line.pipe.subtract(c));
                if (product == null) check(!(be instanceof IFluidStandardSenderMK2), "Receiver exposes a sender");
                var restored = reload(world, c, true);
                check(received(restored) == dose && same(input(restored), actualFeed), "Reload lost input " + describe(input(restored)));
                if (recipe != null) check(id(recipe).equals(selected(restored)), "Reload lost recipe " + selected(restored));
                if (product != null) {
                    int stored = turbine ? output(restored).getMaxFill() : DOSE;
                    check(same(output(restored), product) && output(restored).getFill() == stored,
                            "Reload lost product " + describe(output(restored)));
                }
                src.getFluidTank().setFill(13);
                h.runAtTickTime(85, () -> {
                    check(src.getFluidTank().isEmpty() && received(restored) == dose + 13,
                            "No resubscription after load, source=" + src.getFluidTank().getFill() + " received=" + received(restored));
                    world.removeBlock(line.end(), false);
                    world.removeBlock(line.pipe, false);
                    if (product != null) {
                        int expected = DOSE;
                        if (turbine) {
                            var trait = FluidType.getTrait(actualFeed, FT_Coolable.class);
                            // TileEntityTurbineBase consumes only whole operations in ceil(fill * fraction).
                            int remaining = dose + 13;
                            double fraction = restored instanceof MachineIndustrialTurbineBlockEntity ? 0.2D : 1D;
                            while (Math.ceil(remaining * fraction) >= trait.amountReq) remaining -= trait.amountReq;
                            int ops = (dose + 13 - remaining) / trait.amountReq;
                            check(ops > 0, "Test dose below the turbine threshold");
                            expected += ops * trait.amountProduced;
                            output(restored).setFill(DOSE);
                        }
                        drain(h, c, line, product, expected, second == null);
                    }
                    if (second != null) changeRecipe(h, c, line, second, actualFeed, replacement);
                    else if (product == null) h.succeed();
                });
            });
        });
    }

    private static boolean same(FluidTank tank, Fluid type) {
        return VanillaFluidEquivalence.sameSubstance(tank.getTankType(), type);
    }

    private static String describe(FluidTank tank) {
        return HbmFluidRegistry.getFluidName(tank.getTankType()) + " " + tank.getFill() + "/" + tank.getMaxFill();
    }

    private static void drain(GameTestHelper h, BlockPos c, Port line, Fluid product, int expected, boolean finish) {
        var world = h.getLevel();
        var be = world.getBlockEntity(c);
        if (!(be instanceof IFluidStandardReceiverMK2)) reload(world, c, true);
        var sink = barrel(world, line.end(), product, 0, 0);
        duct(world, line.pipe, product);
        h.runAtTickTime(145, () -> {
            var current = world.getBlockEntity(c);
            check(sink.getFluidTank().getFill() == expected && output(current).isEmpty(),
                    "Exhaust " + describe(output(current)) + " sink=" + describe(sink.getFluidTank()) + " expected=" + expected);
            world.removeBlock(line.end(), false);
            world.removeBlock(line.pipe, false);
            if (current instanceof MachinePrecAssBlockEntity precision) {
                precision.assemblerModule.setupTanks(precisionRecipe(HELIUM4.getSource(), PERFLUOROMETHYL.getSource(), 4000));
                check(input(precision).isEmpty() && same(input(precision), HELIUM4.getSource())
                        && input(precision).getMaxFill() == 8000, "Precision switch " + describe(input(precision)));
            }
            if (finish) h.succeed();
        });
    }

    private static void changeRecipe(GameTestHelper h, BlockPos c, Port line, String second, Fluid old, Fluid replacement) {
        var world = h.getLevel();
        h.runAtTickTime(150, () -> {
            var be = world.getBlockEntity(c);
            select(be, second);
            check(same(input(be), replacement) && input(be).isEmpty(), "Delayed second recipe " + describe(input(be)));
            duct(world, line.pipe, old);
            var source = barrel(world, line.end(), old, 2, DOSE);
            h.runAtTickTime(180, () -> {
                check(same(input(be), replacement) && input(be).isEmpty() && source.getFluidTank().getFill() == DOSE,
                        "Old feed accepted or recipe did not switch " + describe(input(be)) + " recipe=" + selected(be));
                source.getFluidTank().conform(replacement).setFill(DOSE);
                ((FluidDuctBlockEntity) world.getBlockEntity(line.pipe)).setFluidType(replacement);
                h.runAtTickTime(220, () -> {
                    check(source.getFluidTank().isEmpty() && input(be).getFill() == DOSE && same(input(be), replacement),
                            "Retyped duct failed " + describe(input(be)) + " source=" + describe(source.getFluidTank()));
                    var next = reload(world, c);
                    check(id(second).equals(selected(next)) && input(next).getFill() == DOSE && same(input(next), replacement),
                            "Second recipe lost on reload " + selected(next) + " " + describe(input(next)));
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void assemblerFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.ADVANCED_ASSEMBLY_MACHINE.get(), "assembler/bronzetubes", PERFLUOROMETHYL_COLD.getSource(), PERFLUOROMETHYL.getSource(),
                "assembler/entanglementkit", XENON.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void chemPlantFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.CHEMICAL_PLANT.get(), "chemplant/biofuel", BIOGAS.getSource(), BIOFUEL.getSource(),
                "chemplant/asphalt", BITUMEN.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void chemFactoryFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.CHEMICAL_FACTORY.get(), "chemplant/biofuel", BIOGAS.getSource(), BIOFUEL.getSource(),
                "chemplant/asphalt", BITUMEN.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void purexFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.PUREX.get(), "purex/watzboron", KEROSENE.getSource(), WATZ.getSource(),
                "purex/thoriumsalt", THORIUM_SALT_DEPLETED.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void precisionFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MACHINE_PRECASS.get(), null, PERFLUOROMETHYL.getSource(), HELIUM4.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void rockMillFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MACHINE_ROCKMILL.get(), "rockmill/basalt", WATER.getSource(), COLLOID.getSource(),
                "rockmill/clay", COLLOID.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void computerFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MACHINE_SUPERCOMPUTER.get(), "supercomputer/flightcalc_water", WATER.getSource(), SPENTSTEAM.getSource(),
                "supercomputer/flightcalc_helium", HELIUM4.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void plasmaFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.PLASMA_FORGE.get(), "plasma_forge/bronzetubes", PERFLUOROMETHYL_COLD.getSource(), null,
                "plasma_forge/cmbtubes", REFORMGAS.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void mixerFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MIXER.get(), null, null, BIOFUEL.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void injectorFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.CORE_INJECTOR.get(), null, DEUTERIUM.getSource(), null,
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void centrifugeFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MACHINE_GASCENT.get(), null, UF6.getSource(), null,
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void crystallizerFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.CRYSTALLIZER.get(), null, PEROXIDE.getSource(), null,
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void solidifierFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.SOLIDIFIER.get(), null, WATER.getSource(), null,
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void combinationFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.COMBINATION_OVEN.get(), null, null, COALCREOSOTE.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void fireboxFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.FIREBOX.get(), null, null, SMOKE.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void heatingOvenFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.HEATING_OVEN.get(), null, null, SMOKE.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void steamFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.STEAM_TURBINE.get(), null, STEAM.getSource(), SPENTSTEAM.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void largeFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MACHINE_LARGE_TURBINE.get(), null, STEAM.getSource(), SPENTSTEAM.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void industrialFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.INDUSTRIAL_TURBINE.get(), null, STEAM.getSource(), SPENTSTEAM.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void chungusFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.MACHINE_CHUNGUS.get(), null, STEAM.getSource(), SPENTSTEAM.getSource(),
                null, null);
    }

    @GameTest(template = "empty15x7x15", batch = "machine_fluid_ports", timeoutTicks = 260)
    public static void assemblyFactoryFluidPort(GameTestHelper h) {
        exercise(h, ModBlocks.ASSEMBLY_FACTORY.get(), "assembler/bronzetubes", PERFLUOROMETHYL_COLD.getSource(), PERFLUOROMETHYL.getSource(),
                "assembler/entanglementkit", XENON.getSource());
    }

    private static BlockPos center(GameTestHelper h) {
        return h.absolutePos(new BlockPos(7, 1, 7));
    }

    private static int fill(MachineFluidTankBlockEntity b) {
        return b.getFluidTank().getFill();
    }

    private static void amounts(int a, int b, MachineFluidTankBlockEntity first, MachineFluidTankBlockEntity second) {
        check(fill(first) == a && fill(second) == b, "Expected " + a + "/" + b + " got " + fill(first) + "/" + fill(second));
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 130)
    public static void directProvisionModesAndPartialAcceptance(GameTestHelper h) {
        var world = h.getLevel();
        var c = center(h);
        var water = WATER.getSource();
        var a = barrel(world, c, water, 3, 701);
        var b = barrel(world, c.east(), water, 0, 0);
        h.runAtTickTime(10, () -> {
            amounts(701, 0, a, b);
            b.setMode((short) 2);
            a.setMode((short) 2);
        });
        h.runAtTickTime(20, () -> {
            amounts(701, 0, a, b);
            b.setMode((short) 0);
            b.getFluidTank().conform(STEAM.getSource());
        });
        h.runAtTickTime(30, () -> {
            amounts(701, 0, a, b);
            b.getFluidTank().conform(water, 1);
        });
        h.runAtTickTime(40, () -> {
            amounts(701, 0, a, b);
            b.getFluidTank().conform(water, 0).setFill(b.getFluidTank().getMaxFill() - 13);
        });
        h.runAtTickTime(50, () -> {
            amounts(688, b.getFluidTank().getMaxFill(), a, b);
            b.getFluidTank().setFill(0);
        });
        h.runAtTickTime(60, () -> {
            amounts(0, 688, a, b);
            a.setMode((short) 0);
            b.setMode((short) 1);
        });
        h.runAtTickTime(70, () -> {
            amounts(688, 0, a, b);
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 150)
    public static void splitMergeRepaintAndReloadDuct(GameTestHelper h) {
        var world = h.getLevel();
        var c = center(h);
        var water = WATER.getSource();
        var a = barrel(world, c.west(2), water, 2, 101);
        var b = barrel(world, c.east(2), water, 0, 0);
        duct(world, c.west(), water);
        duct(world, c.east(), water);
        duct(world, c, STEAM.getSource());
        h.runAtTickTime(20, () -> {
            amounts(101, 0, a, b);
            ((FluidDuctBlockEntity) world.getBlockEntity(c)).setFluidType(water);
        });
        h.runAtTickTime(45, () -> {
            amounts(0, 101, a, b);
            world.removeBlock(c, false);
        });
        h.runAtTickTime(55, () -> a.getFluidTank().setFill(103));
        h.runAtTickTime(75, () -> {
            amounts(103, 101, a, b);
            duct(world, c, water);
        });
        h.runAtTickTime(95, () -> {
            amounts(0, 204, a, b);
            var d = (FluidDuctBlockEntity) reload(world, c);
            check(d.getFluidType() == water, "Reload lost duct type");
            a.getFluidTank().setFill(107);
        });
        h.runAtTickTime(125, () -> {
            amounts(0, 311, a, b);
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 125)
    public static void weightedDemandAndLowPriorityBuffer(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var water = WATER.getSource();
        duct(w, c, water);
        var src = barrel(w, c.west(), water, 2, 0);
        var a = barrel(w, c.north(), water, 0, 0);
        var b = barrel(w, c.east(), water, 0, 0);
        var buffer = barrel(w, c.south(), water, 1, 0);
        int cap = a.getFluidTank().getMaxFill();
        a.getFluidTank().setFill(cap - 1000);
        b.getFluidTank().setFill(cap - 3000);
        // Wait for both subscriptions before introducing a limited supply.
        h.runAtTickTime(25, () -> src.getFluidTank().setFill(400));
        h.runAtTickTime(45, () -> {
            amounts(cap - 900, cap - 2700, a, b);
            amounts(0, 0, src, buffer);
            src.getFluidTank().setFill(3607);
        });
        h.runAtTickTime(70, () -> {
            amounts(cap, cap, a, b);
            amounts(0, 7, src, buffer);
            a.getFluidTank().drainMb(9);
        });
        h.runAtTickTime(95, () -> {
            amounts(cap - 2, 0, a, buffer);
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 110)
    public static void providerSharesRoundingAndConservation(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var water = WATER.getSource();
        duct(w, c, water);
        var a = barrel(w, c.west(), water, 2, 1000);
        var b = barrel(w, c.east(), water, 2, 3000);
        var sink = barrel(w, c.south(), water, 0, 0);
        int cap = sink.getFluidTank().getMaxFill();
        sink.getFluidTank().setFill(cap);
        h.runAtTickTime(25, () -> sink.getFluidTank().drainMb(400));
        h.runAtTickTime(45, () -> {
            amounts(900, 2700, a, b);
            check(fill(sink) == cap, "Partial sink " + fill(sink));
            sink.getFluidTank().drainMb(7);
        });
        h.runAtTickTime(65, () -> {
            check(fill(sink) == cap && fill(a) + fill(b) == 3593 && (fill(a) == 898 || fill(a) == 899),
                    "Remainder debit " + fill(a) + "/" + fill(b) + " sink=" + fill(sink));
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 115)
    public static void pressureIsolationAndFullReceiver(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var water = WATER.getSource();
        duct(w, c, water);
        var source = barrel(w, c.west(), water, 2, 0);
        var plain = barrel(w, c.north(), water, 0, 0);
        var pressurized = barrel(w, c.east(), water, 0, 0);
        source.getFluidTank().withPressure(1).setFill(83);
        pressurized.getFluidTank().withPressure(1);
        int cap = pressurized.getFluidTank().getMaxFill();
        pressurized.getFluidTank().setFill(cap - 31);
        h.runAtTickTime(35, () -> {
            amounts(52, cap, source, pressurized);
            check(fill(plain) == 0, "Cross-pressure leak " + fill(plain));
            var restored = (MachineFluidTankBlockEntity) reload(w, c.east());
            check(restored.getFluidTank().getPressure() == 1 && fill(restored) == cap, "Pressure lost on load");
            restored.getFluidTank().drainMb(70);
            h.runAtTickTime(65, () -> {
                amounts(0, cap - 18, source, restored);
                check(fill(plain) == 0, "Wrong pressure after reload");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 125)
    public static void factorySameFluidAcrossLanes(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var factory = (MachineChemicalFactoryBlockEntity) place(w, c, ModBlocks.CHEMICAL_FACTORY.get());
        factory.setSelectedRecipe(0, id("chemplant/asphalt"));
        factory.setSelectedRecipe(2, id("chemplant/asphalt"));
        var type = BITUMEN.getSource();
        var p = port(w, factory, type);
        duct(w, p.pipe, type);
        var src = barrel(w, p.end(), type, 2, 101);
        var tanks = factory.getInputTanks();
        h.runAtTickTime(35, () -> {
            check(tanks[0].getFill() == 51 && tanks[6].getFill() == 50 && fill(src) == 0,
                    "Lane split " + describe(tanks[0]) + " " + describe(tanks[6]) + " source=" + fill(src));
            for (int i = 0; i < tanks.length; i++) {
                if (i != 0 && i != 6) check(tanks[i].isEmpty(), "Unexpected fluid in lane slot " + i);
            }
            factory.setSelectedRecipe(0, id("chemplant/aggregate"));
            src.getFluidTank().setFill(33);
        });
        h.runAtTickTime(75, () -> {
            check(tanks[0].isEmpty() && tanks[6].getFill() == 83 && fill(src) == 0,
                    "Lane isolation " + describe(tanks[0]) + " " + describe(tanks[6]));
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 115)
    public static void injectorDirectProvisionAndPipeTogether(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var injector = (MachineCoreInjectorBlockEntity) place(w, c, ModBlocks.CORE_INJECTOR.get());
        var direct = barrel(w, c.west(), DEUTERIUM.getSource(), 2, 191);
        duct(w, c.east(), TRITIUM.getSource());
        var remote = barrel(w, c.east(2), TRITIUM.getSource(), 2, 311);
        h.runAtTickTime(35, () -> {
            var tanks = injector.getReceivingTanks();
            amounts(0, 0, direct, remote);
            check(tanks[0].getFill() == 191 && tanks[1].getFill() == 311, "Injector mixed feeds");
            direct.getFluidTank().conform(WATER.getSource()).setFill(23);
            remote.getFluidTank().setFill(37);
        });
        h.runAtTickTime(70, () -> {
            amounts(23, 0, direct, remote);
            var t = ((MachineCoreInjectorBlockEntity) reload(w, c)).getReceivingTanks();
            check(t[0].getFill() == 191 && t[1].getFill() == 348 && same(t[0], DEUTERIUM.getSource())
                    && same(t[1], TRITIUM.getSource()), "Injector reload " + describe(t[0]) + " " + describe(t[1]));
            h.succeed();
        });
    }

    private static MachineFluidTankBlockEntity line(ServerLevel w, BlockPos pipe, Direction dir, Fluid type, int amount) {
        duct(w, pipe, type);
        return barrel(w, pipe.relative(dir), type, amount > 0 ? 2 : 0, amount);
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_production", timeoutTicks = 210)
    public static void chemicalPlantLiveRecipeAndPortReload(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var plant = (MachineChemicalPlantBlockEntity) place(w, c, ModBlocks.CHEMICAL_PLANT.get());
        plant.setSelectedRecipe(id("chemplant/biofuel"));
        plant.setEnergyStored(50000);
        var gas = line(w, c.east(2), Direction.EAST, BIOGAS.getSource(), 1500);
        var alcohol = line(w, c.west(2), Direction.WEST, ETHANOL.getSource(), 249);
        var sink = line(w, c.north(2), Direction.NORTH, BIOFUEL.getSource(), 0);
        h.runAtTickTime(40, () -> {
            amounts(0, 0, gas, alcohol);
            var ins = plant.getReceivingTanks();
            check(ins[0].getFill() == 1500 && ins[1].getFill() == 249 && ins[2].isEmpty() && fill(sink) == 0,
                    "Short recipe consumed inputs " + describe(ins[0]) + " " + describe(ins[1]));
            reload(w, c.west());
            reload(w, c.north());
            reload(w, c);
            alcohol.getFluidTank().setFill(1);
        });
        h.runAtTickTime(165, () -> {
            var restored = (MachineChemicalPlantBlockEntity) w.getBlockEntity(c);
            amounts(0, 1000, alcohol, sink);
            for (var t : restored.getAllTanks()) check(t.isEmpty(), "Unexpected residue " + describe(t));
            check(restored.getEnergyStored() < 50000, "Recipe used no power");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_production", timeoutTicks = 200)
    public static void chemicalFactoryProcessAndCoolantCircuits(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var f = (MachineChemicalFactoryBlockEntity) place(w, c, ModBlocks.CHEMICAL_FACTORY.get());
        f.setSelectedRecipe(0, id("chemplant/biofuel"));
        f.setEnergyStored(100000);
        var gas = line(w, c.east(3).north(), Direction.EAST, BIOGAS.getSource(), 1500);
        var alcohol = line(w, c.east(3).south(), Direction.EAST, ETHANOL.getSource(), 250);
        var product = line(w, c.west(3).north(), Direction.WEST, BIOFUEL.getSource(), 0);
        var coolant = line(w, c.north(3).east(), Direction.NORTH, WATER.getSource(), 0);
        var exhaust = line(w, c.south(3).east(), Direction.SOUTH, SPENTSTEAM.getSource(), 0);
        h.runAtTickTime(45, () -> {
            amounts(0, 0, gas, alcohol);
            amounts(0, 0, product, exhaust);
            check(f.getInputTanks()[0].getFill() == 1500 && f.getInputTanks()[1].getFill() == 250, "Ran without cooling");
            coolant.setMode((short) 2);
            coolant.getFluidTank().setFill(4000);
        });
        h.runAtTickTime(155, () -> {
            check(fill(product) == 1000, "Factory product " + fill(product) + " coolant=" + fill(coolant)
                    + " water=" + describe(f.getWaterTank()) + " spent=" + fill(exhaust));
            check(fill(exhaust) > 0 && fill(exhaust) % 100 == 0 && f.getSpentSteamTank().isEmpty()
                    && fill(coolant) + f.getWaterTank().getFill() + fill(exhaust) == 4000,
                    "Cooling imbalance " + fill(coolant) + "/" + describe(f.getWaterTank()) + "/" + fill(exhaust));
            for (var t : f.getInputTanks()) check(t.isEmpty(), "Unexpected recipe input " + describe(t));
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_production", timeoutTicks = 205)
    public static void mixerContinuousLinesAndIdentifierChange(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachineMixerBlockEntity) place(w, c, ModBlocks.MIXER.get());
        m.setEnergyStored(50000);
        identifier(m, MachineMixerBlockEntity.SLOT_FLUID_ID, DIESEL_REFORM.getSource());
        var a = line(w, c.east(), Direction.EAST, DIESEL.getSource(), 913);
        var b = line(w, c.west(), Direction.WEST, REFORMATE.getSource(), 117);
        var sink = line(w, c.north(), Direction.NORTH, DIESEL_REFORM.getSource(), 0);
        h.runAtTickTime(105, () -> {
            amounts(0, 0, a, b);
            check(fill(sink) == 1000 && m.tanks[0].getFill() == 13 && m.tanks[1].getFill() == 17,
                    "Mix balance " + describe(m.tanks[0]) + " " + describe(m.tanks[1]) + " product=" + fill(sink));
            identifier(m, MachineMixerBlockEntity.SLOT_FLUID_ID, DIESEL_CRACK_REFORM.getSource());
        });
        h.runAtTickTime(130, () -> {
            check(same(m.tanks[0], DIESEL_CRACK.getSource()) && m.tanks[0].isEmpty() && m.tanks[1].getFill() == 17,
                    "Recipe must retain unchanged input " + describe(m.tanks[0]) + " " + describe(m.tanks[1]));
            a.getFluidTank().setFill(109);
            b.getFluidTank().setFill(19);
        });
        h.runAtTickTime(165, () -> {
            amounts(109, 0, a, b);
            check(m.tanks[1].getFill() == 36 && fill(sink) == 1000, "Wrong mixer network after switch");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_production", timeoutTicks = 310)
    public static void centrifugeAdjacentCascadeAndGap(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var first = (MachineGasCentBlockEntity) place(w, c, ModBlocks.MACHINE_GASCENT.get());
        var next = (MachineGasCentBlockEntity) place(w, c.south(2), ModBlocks.MACHINE_GASCENT.get());
        var src = line(w, c.east(), Direction.EAST, UF6.getSource(), 400);
        first.setEnergyStored(100000);
        h.runAtTickTime(205, () -> {
            check(fill(src) == 0 && first.getInputTank().getFill() == 0 && first.getOutputTank().getFill() == 300
                    && next.getInputTank().getFill() == 0, "Cascade crossed gap or failed to enrich " + first.getOutputTank().getFill());
            place(w, c.south(), ModBlocks.MACHINE_GASCENT.get());
        });
        h.runAtTickTime(235, () -> {
            var middle = (MachineGasCentBlockEntity) reload(w, c.south());
            check(first.getOutputTank().getFill() == 0 && middle.getInputTank().getFill() == 300
                    && middle.getInputTank().getTankType() == first.getOutputTank().getTankType(), "Missing cascade transfer");
            h.runAtTickTime(265, () -> {
                check(middle.getInputTank().getFill() == 300 && next.getInputTank().getFill() == 0, "Cascade stage reset after reload");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_production", timeoutTicks = 170)
    public static void solidifierRequiresIdentifierAndRejectsOldNetwork(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachineSolidifierBlockEntity) place(w, c, ModBlocks.SOLIDIFIER.get());
        var p = c.above().east(2);
        var source = line(w, p, Direction.EAST, WATER.getSource(), 251);
        h.runAtTickTime(30, () -> {
            check(input(m).isEmpty() && fill(source) == 251 && m.getDemand(WATER.getSource(), 0) == 0,
                    "Unconfigured solidifier accepted " + describe(input(m)));
            identifier(m, MachineSolidifierBlockEntity.SLOT_FLUID_ID, WATER.getSource());
        });
        h.runAtTickTime(65, () -> {
            check(input(m).getFill() == 251 && fill(source) == 0, "Water not received");
            identifier(m, MachineSolidifierBlockEntity.SLOT_FLUID_ID, BITUMEN.getSource());
        });
        h.runAtTickTime(80, () -> source.getFluidTank().setFill(111));
        h.runAtTickTime(115, () -> {
            check(input(m).isEmpty() && same(input(m), BITUMEN.getSource()) && fill(source) == 111,
                    "Old network leaked after identifier change " + describe(input(m)));
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_production", timeoutTicks = 130)
    public static void industrialTurbineLeverCapacityAndReload(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachineIndustrialTurbineBlockEntity) place(w, c, ModBlocks.INDUSTRIAL_TURBINE.get());
        int in = input(m).getMaxFill(), out = output(m).getMaxFill();
        var p = port(w, m, STEAM.getSource());
        check(m.pullLever(), "Idle lever locked");
        var source = line(w, p.pipe, p.outward, STEAM.getSource(), 1000);
        h.runAtTickTime(35, () -> {
            check(fill(source) == 1000 && input(m).isEmpty(), "Old steam grade entered hot turbine");
            var next = (MachineIndustrialTurbineBlockEntity) reload(w, c);
            check(input(next).getMaxFill() == in / 10 && output(next).getMaxFill() == out / 10
                    && same(input(next), HOTSTEAM.getSource()) && same(output(next), STEAM.getSource()),
                    "Lost resized tanks " + describe(input(next)) + " " + describe(output(next)));
            check(next.pullLever() && next.pullLever() && input(next).getMaxFill() == in / 1000
                    && same(input(next), ULTRAHOTSTEAM.getSource()), "Steam grade scaling");
            check(next.pullLever() && input(next).getMaxFill() == in && output(next).getMaxFill() == out, "Capacity drift");
        });
        h.runAtTickTime(90, () -> {
            check(fill(source) == 0, "Turbine not reconnected");
            var restored = w.getBlockEntity(c);
            var trait = FluidType.getTrait(STEAM.getSource(), FT_Coolable.class);
            check(output(restored).getFill() > 0 && input(restored).getFill() * trait.amountProduced
                    + output(restored).getFill() * trait.amountReq == 1000 * trait.amountProduced,
                    "Steam balance " + describe(input(restored)) + " " + describe(output(restored)));
            h.succeed();
        });
    }

    private static net.minecraftforge.fluids.FluidStack stack(Fluid type, int amount) {
        return new net.minecraftforge.fluids.FluidStack(type, amount);
    }

    private static void factoryPortIsolation(GameTestHelper h, Block block, String recipe, Fluid feed) {
        var w = h.getLevel();
        var c = center(h);
        var machine = place(w, c, block);
        select(machine, recipe);
        var process = c.east(2).north();
        var coolant = c.north(2).east();
        h.runAtTickTime(12, () -> {
            var a = FluidBlockAccess.getFluidHandler(w, process, Direction.EAST);
            var b = FluidBlockAccess.getFluidHandler(w, coolant, Direction.NORTH);
            check(a != null && b != null && b.getTanks() == 2, "Missing dedicated cooling handler");
            var water = stack(WATER.getSource(), 250);
            var reagent = stack(feed, 123);
            check(a.fill(water, SIMULATE) == 0 && b.fill(reagent, SIMULATE) == 0, "Factory circuits crossed");
            check(a.fill(reagent, SIMULATE) == 123 && b.fill(water, SIMULATE) == 250
                    && input(machine).isEmpty() && b.getFluidInTank(0).isEmpty(), "Simulation mutated tanks or rejected valid fill");
            check(a.fill(reagent, EXECUTE) == 123 && b.fill(water, EXECUTE) == 250
                    && input(machine).getFill() == 123 && b.getFluidInTank(0).getAmount() == 250, "Capability fill mismatch");
            check(a.drain(250, EXECUTE).isEmpty() && b.drain(250, EXECUTE).isEmpty(), "Drained a feed tank");
            reload(w, c);
        });
        h.runAtTickTime(32, () -> {
            var b = FluidBlockAccess.getFluidHandler(w, coolant, Direction.NORTH);
            check(b != null && b.getFluidInTank(0).getAmount() == 250 && b.fill(stack(WATER.getSource(), 1), EXECUTE) == 1,
                    "Stale cooling handler after controller replacement");
            var owner = (IFluidStandardTransceiverMK2) w.getBlockEntity(c);
            var all = owner.getAllTanks();
            check(all[all.length - 2].getFill() == 251, "Write went to removed controller");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 90)
    public static void chemicalFactorySeparateCapabilities(GameTestHelper h) {
        factoryPortIsolation(h, ModBlocks.CHEMICAL_FACTORY.get(), "chemplant/biofuel", BIOGAS.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 90)
    public static void assemblyFactorySeparateCapabilities(GameTestHelper h) {
        factoryPortIsolation(h, ModBlocks.ASSEMBLY_FACTORY.get(), "assembler/bronzetubes", PERFLUOROMETHYL_COLD.getSource());
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 140)
    public static void directProvisionThroughMultiblockAndBlockedFace(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachineChemicalPlantBlockEntity) place(w, c, ModBlocks.CHEMICAL_PLANT.get());
        m.setSelectedRecipe(id("chemplant/biofuel"));
        var a = barrel(w, c.east(2), BIOGAS.getSource(), 2, 399);
        var b = barrel(w, c.west(2), BIOFUEL.getSource(), 0, 0);
        var blocked = barrel(w, c.north(2).above(), ETHANOL.getSource(), 2, 299);
        output(m).setFill(144);
        check(output(m).getFill() == 144, "Product not ready before first tick " + describe(output(m)));
        h.runAtTickTime(45, () -> {
            amounts(0, 144, a, b);
            check(fill(blocked) == 299 && m.getInputTanks()[1].isEmpty(), "Transferred through structural casing");
            check(input(m).getFill() == 399 && output(m).isEmpty(), "Direct multiblock balance");
            m.setSelectedRecipe(id("chemplant/asphalt"));
        });
        h.runAtTickTime(65, () -> a.getFluidTank().setFill(307));
        h.runAtTickTime(100, () -> {
            check(fill(a) == 307 && input(m).isEmpty(), "Port retained a stale direct connection");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 135)
    public static void largeTankTransferLimitAndBarrelSpeed(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var tank = (MachineFluidTankBlockEntity) place(w, c, ModBlocks.FLUID_TANK.get());
        var water = WATER.getSource();
        tank.getFluidTank().conform(water);
        tank.setMode((short) 2);
        var p = port(w, tank, water);
        var sink = line(w, p.pipe, p.outward, water, 0);
        h.runAtTickTime(25, () -> {
            check(sink.getReceiverSpeed(water, 0) == 1_000_000_000L && sink.getProviderSpeed(water, 0) == 0, "Barrel mode speed");
            tank.getFluidTank().setFill(100000);
            check(tank.getProviderSpeed(water, 0) == 1000, "Tank percentage speed " + describe(tank.getFluidTank()));
            tank.getFluidTank().setFill(4000);
            check(tank.getProviderSpeed(water, 0) == 500, "Tank minimum speed");
        });
        h.runAtTickTime(28, () -> {
            check(fill(sink) > 0 && fill(sink) <= 1500 && fill(tank) + fill(sink) == 4000,
                    "Tank rate or duplicate supply " + fill(tank) + "/" + fill(sink));
        });
        h.runAtTickTime(65, () -> {
            amounts(0, 4000, tank, sink);
            tank.setMode((short) 0);
            tank.getFluidTank().setFill(tank.getFluidTank().getMaxFill() - 1500);
            sink.setMode((short) 2);
            check(tank.getReceiverSpeed(water, 0) == 500 && sink.getProviderSpeed(water, 0) == 1_000_000_000L, "Reversed limits");
        });
        h.runAtTickTime(110, () -> {
            amounts(tank.getFluidTank().getMaxFill(), 2500, tank, sink);
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 120)
    public static void equalOutletSplitRemainderAndSaturation(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var f = (MachineChemicalFactoryBlockEntity) place(w, c, ModBlocks.CHEMICAL_FACTORY.get());
        for (int i = 0; i < 3; i++) f.setSelectedRecipe(i, id("chemplant/biofuel"));
        var t = f.getOutputTanks();
        int cap = 16000;
        var sink = line(w, c.east(3).north(), Direction.EAST, BIOFUEL.getSource(), 0);
        check(sink.getFluidTank().getMaxFill() == cap, "Unexpected barrel size");
        sink.getFluidTank().setFill(cap - 101);
        h.runAtTickTime(20, () -> {
            t[0].setFill(5);
            t[3].setFill(100);
            t[6].setFill(100);
        });
        h.runAtTickTime(55, () -> {
            // 1.7.10 IFluidStandardSenderMK2 takes 5,33,33 and then the remaining 30 in tank order.
            check(t[0].isEmpty() && t[3].getFill() == 37 && t[6].getFill() == 67 && fill(sink) == cap,
                    "Output split " + t[0].getFill() + "/" + t[3].getFill() + "/" + t[6].getFill() + " sink=" + fill(sink));
            sink.getFluidTank().drainMb(104);
        });
        h.runAtTickTime(85, () -> {
            check(t[3].isEmpty() && t[6].isEmpty() && fill(sink) == cap, "Output remainder not drained");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 125)
    public static void twoMachinePortsWithoutDuct(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var first = (MachineRockMillBlockEntity) place(w, c, ModBlocks.MACHINE_ROCKMILL.get());
        var next = (MachineRockMillBlockEntity) place(w, c.east(5), ModBlocks.MACHINE_ROCKMILL.get());
        first.setSelectedRecipe(id("rockmill/basalt"));
        next.setSelectedRecipe(id("rockmill/clay"));
        check(same(output(first), COLLOID.getSource()) && same(input(next), COLLOID.getSource()), "Colloid routes missing");
        output(first).setFill(751);
        h.runAtTickTime(45, () -> {
            check(output(first).isEmpty() && input(next).getFill() == 751,
                    "Adjacent ports " + describe(output(first)) + " -> " + describe(input(next)));
            next.setSelectedRecipe(id("rockmill/basalt"));
            output(first).setFill(97);
        });
        h.runAtTickTime(90, () -> {
            check(input(next).isEmpty() && output(first).getFill() == 97, "Adjacent ports ignored changed recipe");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 125)
    public static void crystallizerSwitchAndRejectStalePeroxide(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachineCrystallizerBlockEntity) place(w, c, ModBlocks.CRYSTALLIZER.get());
        var p = port(w, m, PEROXIDE.getSource());
        var source = line(w, p.pipe, p.outward, PEROXIDE.getSource(), 200);
        h.runAtTickTime(35, () -> {
            check(input(m).getFill() == 200 && fill(source) == 0, "No default peroxide");
            identifier(m, 7, WATER.getSource());
        });
        h.runAtTickTime(50, () -> source.getFluidTank().setFill(111));
        h.runAtTickTime(75, () -> {
            check(fill(source) == 111 && input(m).isEmpty() && same(input(m), WATER.getSource()), "Peroxide filter stale");
            source.getFluidTank().conform(WATER.getSource()).setFill(301);
            ((FluidDuctBlockEntity) w.getBlockEntity(p.pipe)).setFluidType(WATER.getSource());
        });
        h.runAtTickTime(110, () -> {
            var next = reload(w, c);
            check(fill(source) == 0 && same(input(next), WATER.getSource()) && input(next).getFill() == 301,
                    "Reload reverted crystallizer " + describe(input(next)));
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 110)
    public static void centrifugeRejectsUnselectedAndChangesFeed(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachineGasCentBlockEntity) place(w, c, ModBlocks.MACHINE_GASCENT.get());
        var source = line(w, c.east(), Direction.EAST, PUF6.getSource(), 137);
        h.runAtTickTime(25, () -> {
            check(fill(source) == 137 && m.getInputTank().getFill() == 0, "Centrifuge ignored selected feed");
            identifier(m, 5, PUF6.getSource());
        });
        h.runAtTickTime(60, () -> {
            check(fill(source) == 0 && m.getInputTank().getFill() == 137 && same(input(m), PUF6.getSource()),
                    "Feed switch failed " + describe(input(m)) + " source=" + fill(source));
            identifier(m, 5, WATER.getSource());
        });
        h.runAtTickTime(85, () -> {
            var next = (MachineGasCentBlockEntity) reload(w, c);
            check(next.getInputTank().getFill() == 137 && same(input(next), PUF6.getSource()), "Invalid identifier cleared feed");
            h.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = "fluid_network", timeoutTicks = 105)
    public static void precisionResizingAndOverfillAcrossReload(GameTestHelper h) {
        var w = h.getLevel();
        var c = center(h);
        var m = (MachinePrecAssBlockEntity) place(w, c, ModBlocks.MACHINE_PRECASS.get());
        var type = PERFLUOROMETHYL.getSource();
        m.assemblerModule.setupTanks(precisionRecipe(type, HELIUM4.getSource(), 4000));
        var p = port(w, m, type);
        var source = line(w, p.pipe, p.outward, type, 8011);
        h.runAtTickTime(35, () -> {
            check(input(m).getMaxFill() == 8000 && input(m).getFill() == 8000 && fill(source) == 11,
                    "Resized capacity " + describe(input(m)) + " source=" + fill(source));
            var next = (MachinePrecAssBlockEntity) reload(w, c);
            check(input(next).getMaxFill() == 8000 && input(next).getFill() == 8000, "Capacity lost " + describe(input(next)));
            input(next).drainMb(101);
            next.assemblerModule.setupTanks(precisionRecipe(type, HELIUM4.getSource(), 500));
            check(input(next).getMaxFill() == 7899 && input(next).getFill() == 7899, "Same-fluid resize discarded contents");
            next.assemblerModule.setupTanks(null);
            check(input(next).getFill() == 7899, "Null recipe reset the tank");
            input(next).drainMb(7500);
            next.assemblerModule.setupTanks(precisionRecipe(type, HELIUM4.getSource(), 500));
            check(input(next).getMaxFill() == 4000, "Missing minimum capacity");
        });
        h.runAtTickTime(75, () -> {
            check(fill(source) == 0 && input(w.getBlockEntity(c)).getFill() == 410, "Remainder lost after resize");
            h.succeed();
        });
    }
}

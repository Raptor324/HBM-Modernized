package com.hbm_m.test;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm_m.api.redstoneoverradio.IRORInfo;
import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.FluidDuctBlock;
import com.hbm_m.block.machines.MachinePWRControllerBlock;
import com.hbm_m.block.machines.PWRBlock;
import com.hbm_m.blockentity.machines.FluidDuctBlockEntity;
import com.hbm_m.blockentity.machines.MachineFluidTankBlockEntity;
import com.hbm_m.blockentity.machines.PWRBlockEntity;
import com.hbm_m.blockentity.machines.PWRControllerBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.liquids.FluidIdentifierItem;
import com.hbm_m.item.nuclear.PWRFuelType;
import com.hbm_m.platform.BlockHooks;
import com.hbm_m.platform.HbmCap;
import com.hbm_m.platform.HbmCaps;
import com.hbm_m.platform.LazyCap;
import com.hbm_m.satellite.RayScanEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

/**
 * Server-side GameTests verifying PWR reactor 1.7.10 parity and core operating logic:
 * assembly (including Issue #300 regression), carrier block replacement & disassembly,
 * raycast connection math, port forwarding (fluid/item/ROR), fission/moderator/coolant lock,
 * passive heat decay below 500 TU, meltdown, and block hardness/explosion resistance.
 */
@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class PWRReactorGameTest {

    private static final String BATCH = "pwr_reactor";

    private PWRReactorGameTest() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static void checkNear(double actual, double expected, double eps, String message) {
        if (Math.abs(actual - expected) > eps) {
            throw new GameTestAssertException(message + " (expected " + expected + ", got " + actual + ")");
        }
    }

    /** Ensures the +/-2 corner chunks checked by PWRControllerBlockEntity are loaded so unloadDelay reaches 0. */
    private static void preloadCornerChunks(ServerLevel level, BlockPos pos) {
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        level.getChunk(cx, cz);
        level.getChunk(cx + 2, cz + 2);
        level.getChunk(cx + 2, cz - 2);
        level.getChunk(cx - 2, cz + 2);
        level.getChunk(cx - 2, cz - 2);
    }

    private record ReactorFixture(BlockPos controllerPos, BlockPos portPos, BlockPos casingPos,
                                  BlockPos fuelPos, Map<BlockPos, Block> expectedParts) {}

    /**
     * Builds a sealed 5x3x4 PWR reactor inside empty15x7x15.
     * Controller at (3,2,1) facing NORTH (interior behind it starts at (3,2,2) = PWR_FUEL, reproducing Issue #300).
     * Interior x=[2..4], y=2, z=[2..3] contains one of every core block type plus one port and one reflector.
     */
    private static ReactorFixture buildStandardReactor(ServerLevel level, GameTestHelper helper) {
        Map<BlockPos, Block> expected = new LinkedHashMap<>();

        BlockPos controllerPos = helper.absolutePos(new BlockPos(3, 2, 1));
        BlockPos portPos = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos casingPos = helper.absolutePos(new BlockPos(5, 2, 2));
        BlockPos fuelPos = helper.absolutePos(new BlockPos(3, 2, 2));
        BlockPos reflectorPos = helper.absolutePos(new BlockPos(3, 2, 4));

        // Shell: x=[1..5], y=[1..3], z=[1..4]
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z <= 4; z++) {
                    BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
                    boolean isInterior = (x >= 2 && x <= 4 && y == 2 && z >= 2 && z <= 3);
                    if (isInterior) continue;

                    Block block;
                    BlockState state;
                    if (pos.equals(controllerPos)) {
                        block = ModBlocks.PWR_CONTROLLER.get();
                        state = block.defaultBlockState().setValue(MachinePWRControllerBlock.FACING, Direction.NORTH);
                    } else if (pos.equals(portPos)) {
                        block = ModBlocks.PWR_PORT.get();
                        state = block.defaultBlockState();
                    } else if (pos.equals(reflectorPos)) {
                        block = ModBlocks.PWR_REFLECTOR.get();
                        state = block.defaultBlockState();
                    } else {
                        block = ModBlocks.PWR_CASING.get();
                        state = block.defaultBlockState();
                    }
                    level.setBlock(pos, state, Block.UPDATE_ALL);
                    boolean touchesCore = (x >= 2 && x <= 4 && y >= 1 && y <= 3 && z >= 2 && z <= 3)
                            && (Math.abs(y - 2) == 1)
                            || (y == 2 && z >= 2 && z <= 3 && (x == 1 || x == 5))
                            || (y == 2 && x >= 2 && x <= 4 && (z == 1 || z == 4));
                    if (!pos.equals(controllerPos) && touchesCore) {
                        expected.put(pos, block);
                    }
                }
            }
        }

        // Interior core blocks
        placeTracked(level, helper, 3, 2, 2, ModBlocks.PWR_FUEL.get(), expected);
        placeTracked(level, helper, 2, 2, 2, ModBlocks.PWR_CONTROL.get(), expected);
        placeTracked(level, helper, 4, 2, 2, ModBlocks.PWR_CHANNEL.get(), expected);
        placeTracked(level, helper, 3, 2, 3, ModBlocks.PWR_NEUTRON_SOURCE.get(), expected);
        placeTracked(level, helper, 2, 2, 3, ModBlocks.PWR_HEATEX.get(), expected);
        placeTracked(level, helper, 4, 2, 3, ModBlocks.PWR_HEATSINK.get(), expected);

        return new ReactorFixture(controllerPos, portPos, casingPos, fuelPos, expected);
    }

    private static void placeTracked(ServerLevel level, GameTestHelper helper, int x, int y, int z,
                                     Block block, Map<BlockPos, Block> expected) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        expected.put(pos, block);
    }

    private static PWRControllerBlockEntity assembleChecked(ServerLevel level, BlockPos controllerPos, Direction facing) {
        MachinePWRControllerBlock block = (MachinePWRControllerBlock) ModBlocks.PWR_CONTROLLER.get();
        block.assemble(level, controllerPos, facing, null);
        BlockEntity be = level.getBlockEntity(controllerPos);
        check(be instanceof PWRControllerBlockEntity, "Missing PWRControllerBlockEntity at " + controllerPos);
        PWRControllerBlockEntity controller = (PWRControllerBlockEntity) be;
        check(controller.assembled, "Expected PWR reactor to assemble at " + controllerPos);
        return controller;
    }

    private static void clearArea(ServerLevel level, GameTestHelper helper, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    level.setBlock(helper.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 120)
    public static void assembleAndDisassemble_carrierBlocksAndIssue300(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);

        // Verify every non-controller part was converted to PWR_BLOCK carrier with exact metadata & BE state
        for (Map.Entry<BlockPos, Block> entry : fx.expectedParts().entrySet()) {
            BlockPos pos = entry.getKey();
            Block orig = entry.getValue();
            BlockState state = level.getBlockState(pos);
            check(state.getBlock() == ModBlocks.PWR_BLOCK.get(),
                    "Expected PWR_BLOCK carrier at " + pos + " (was " + state.getBlock() + ")");
            boolean expectPort = (orig == ModBlocks.PWR_PORT.get());
            check(state.getValue(PWRBlock.PORT) == expectPort,
                    "Wrong PWRBlock.PORT at " + pos + ": expected " + expectPort);
            BlockEntity be = level.getBlockEntity(pos);
            check(be instanceof PWRBlockEntity, "Expected PWRBlockEntity at " + pos);
            PWRBlockEntity pwr = (PWRBlockEntity) be;
            check(fx.controllerPos().equals(pwr.core), "Wrong core pos at " + pos + ": " + pwr.core);
            check(pwr.block == orig, "Wrong stored block at " + pos + ": expected " + orig + ", got " + pwr.block);
        }

        // Verify component counts & capacity
        check(controller.rodCount == 1, "Expected rodCount=1, got " + controller.rodCount);
        check(controller.heatexCount == 1, "Expected heatexCount=1, got " + controller.heatexCount);
        check(controller.channelCount == 1, "Expected channelCount=1, got " + controller.channelCount);
        check(controller.heatsinkCount == 1, "Expected heatsinkCount=1, got " + controller.heatsinkCount);
        check(controller.sourceCount == 1, "Expected sourceCount=1, got " + controller.sourceCount);
        check(controller.connections == 1, "Expected connections=1, got " + controller.connections);
        check(controller.connectionsControlled == 0, "Expected connectionsControlled=0, got " + controller.connectionsControlled);
        check(controller.getPorts().size() == 1, "Expected 1 port, got " + controller.getPorts().size());
        check(controller.getRods().size() == 1, "Expected 1 rod pos, got " + controller.getRods().size());
        check(controller.coreHeatCapacity == 10_500_000L,
                "Expected coreHeatCapacity=10500000, got " + controller.coreHeatCapacity);

        // Verify outer corner (not 6-adjacent to core) stays plain PWR_CASING
        BlockPos cornerPos = helper.absolutePos(new BlockPos(1, 1, 1));
        check(level.getBlockState(cornerPos).getBlock() == ModBlocks.PWR_CASING.get(),
                "Outer shell corner must remain PWR_CASING (not visited by 6-way floodFill)");

        // Break one carrier block and verify full teardown restores all original blocks
        level.destroyBlock(fx.casingPos(), false);
        helper.runAfterDelay(25, () -> {
            check(!controller.assembled, "Controller must be unassembled after breaking a PWR_BLOCK");
            for (Map.Entry<BlockPos, Block> entry : fx.expectedParts().entrySet()) {
                BlockPos pos = entry.getKey();
                Block actual = level.getBlockState(pos).getBlock();
                check(actual == entry.getValue(),
                        "Expected restored block " + entry.getValue() + " at " + pos + ", got " + actual);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 80)
    public static void assembleValidation_rejectsMissingPartsAndUnsealed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MachinePWRControllerBlock ctrlBlock = (MachinePWRControllerBlock) ModBlocks.PWR_CONTROLLER.get();

        // Case 1: missing neutron source (only PWR_FUEL inside casing)
        BlockPos c1 = helper.absolutePos(new BlockPos(2, 2, 1));
        for (int x = 1; x <= 3; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z <= 3; z++) {
                    if (x == 2 && y == 2 && z == 2) continue;
                    BlockPos p = helper.absolutePos(new BlockPos(x, y, z));
                    BlockState s = p.equals(c1)
                            ? ctrlBlock.defaultBlockState().setValue(MachinePWRControllerBlock.FACING, Direction.NORTH)
                            : ModBlocks.PWR_CASING.get().defaultBlockState();
                    level.setBlock(p, s, Block.UPDATE_ALL);
                }
            }
        }
        BlockPos core1 = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(core1, ModBlocks.PWR_FUEL.get().defaultBlockState(), Block.UPDATE_ALL);
        ctrlBlock.assemble(level, c1, Direction.NORTH, null);
        PWRControllerBlockEntity be1 = (PWRControllerBlockEntity) level.getBlockEntity(c1);
        check(be1 != null && !be1.assembled, "Reactor without neutron source must fail assembly");
        check(level.getBlockState(core1).getBlock() == ModBlocks.PWR_FUEL.get(),
                "Failed assembly (no source) must not replace fuel rod with PWR_BLOCK");
        clearArea(level, helper, 1, 1, 1, 3, 3, 3);

        // Case 2: missing fuel rod (only PWR_NEUTRON_SOURCE inside casing)
        for (int x = 1; x <= 3; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z <= 3; z++) {
                    if (x == 2 && y == 2 && z == 2) continue;
                    BlockPos p = helper.absolutePos(new BlockPos(x, y, z));
                    BlockState s = p.equals(c1)
                            ? ctrlBlock.defaultBlockState().setValue(MachinePWRControllerBlock.FACING, Direction.NORTH)
                            : ModBlocks.PWR_CASING.get().defaultBlockState();
                    level.setBlock(p, s, Block.UPDATE_ALL);
                }
            }
        }
        level.setBlock(core1, ModBlocks.PWR_NEUTRON_SOURCE.get().defaultBlockState(), Block.UPDATE_ALL);
        ctrlBlock.assemble(level, c1, Direction.NORTH, null);
        PWRControllerBlockEntity be2 = (PWRControllerBlockEntity) level.getBlockEntity(c1);
        check(be2 != null && !be2.assembled, "Reactor without fuel rod must fail assembly");
        check(level.getBlockState(core1).getBlock() == ModBlocks.PWR_NEUTRON_SOURCE.get(),
                "Failed assembly (no fuel) must not replace neutron source with PWR_BLOCK");

        // Case 3: unsealed casing (expose air on one side of a fuel+source core)
        clearArea(level, helper, 1, 1, 1, 3, 3, 3);
        ReactorFixture fx = buildStandardReactor(level, helper);
        level.setBlock(fx.casingPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ctrlBlock.assemble(level, fx.controllerPos(), Direction.NORTH, null);
        PWRControllerBlockEntity be3 = (PWRControllerBlockEntity) level.getBlockEntity(fx.controllerPos());
        check(be3 != null && !be3.assembled, "Unsealed reactor must fail assembly");
        check(level.getBlockState(fx.fuelPos()).getBlock() == ModBlocks.PWR_FUEL.get(),
                "Failed assembly (unsealed) must not replace fuel rod with PWR_BLOCK");

        helper.succeed();
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 80)
    public static void connectionRaycast_controlledReflectorAndCasingBlocking(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MachinePWRControllerBlock ctrlBlock = (MachinePWRControllerBlock) ModBlocks.PWR_CONTROLLER.get();

        // Shell x=[1..6], y=[1..3], z=[1..3], interior y=2, z=2, x=[2..5]
        BlockPos controllerPos = helper.absolutePos(new BlockPos(2, 2, 1));
        BlockPos reflectorPos = helper.absolutePos(new BlockPos(6, 2, 2));
        for (int x = 1; x <= 6; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 1; z <= 3; z++) {
                    if (y == 2 && z == 2 && x >= 2 && x <= 5) continue;
                    BlockPos p = helper.absolutePos(new BlockPos(x, y, z));
                    BlockState s;
                    if (p.equals(controllerPos)) {
                        s = ctrlBlock.defaultBlockState().setValue(MachinePWRControllerBlock.FACING, Direction.NORTH);
                    } else if (p.equals(reflectorPos)) {
                        s = ModBlocks.PWR_REFLECTOR.get().defaultBlockState();
                    } else {
                        s = ModBlocks.PWR_CASING.get().defaultBlockState();
                    }
                    level.setBlock(p, s, Block.UPDATE_ALL);
                }
            }
        }
        level.setBlock(helper.absolutePos(new BlockPos(2, 2, 2)), ModBlocks.PWR_FUEL.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(helper.absolutePos(new BlockPos(3, 2, 2)), ModBlocks.PWR_CONTROL.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(helper.absolutePos(new BlockPos(4, 2, 2)), ModBlocks.PWR_FUEL.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(helper.absolutePos(new BlockPos(5, 2, 2)), ModBlocks.PWR_NEUTRON_SOURCE.get().defaultBlockState(), Block.UPDATE_ALL);

        PWRControllerBlockEntity controller = assembleChecked(level, controllerPos, Direction.NORTH);
        check(controller.rodCount == 2, "Expected rodCount=2, got " + controller.rodCount);
        check(controller.connectionsControlled == 1,
                "Expected connectionsControlled=1 (fuel-control-fuel), got " + controller.connectionsControlled);
        check(controller.connections == 1,
                "Expected connections=1 (fuel-source-reflector), got " + controller.connections);

        controller.rodLevel = 100.0;
        checkNear(controller.getTotalProcessMultiplier(), controller.connectinFunc(1.0), 1e-9,
                "At rodLevel=100 only uncontrolled connections should count");
        controller.rodLevel = 0.0;
        checkNear(controller.getTotalProcessMultiplier(), controller.connectinFunc(2.0), 1e-9,
                "At rodLevel=0 both controlled and uncontrolled connections should count");

        helper.succeed();
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 80)
    public static void portForwarding_fluidsItemsAndROR(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);

        PWRBlockEntity port = (PWRBlockEntity) level.getBlockEntity(fx.portPos());
        PWRBlockEntity nonPort = (PWRBlockEntity) level.getBlockEntity(fx.casingPos());
        check(port != null && nonPort != null, "Missing PWRBlockEntity on port or casing");

        // Fluid forwarding
        Fluid coolant = ModFluids.COOLANT.getSource();
        check(port.canConnect(coolant, Direction.WEST), "Port must allow fluid connection");
        check(port.getDemand(coolant, 0) == 128_000L, "Expected port coolant demand=128000, got " + port.getDemand(coolant, 0));
        long leftover = port.transferFluid(coolant, 0, 5_000L);
        check(leftover == 0L, "Expected 0 leftover fluid, got " + leftover);
        check(controller.tanks[0].getFill() == 5_000, "Expected tank0 fill=5000, got " + controller.tanks[0].getFill());

        check(!nonPort.canConnect(coolant, Direction.EAST), "Non-port must reject fluid connection");
        check(nonPort.getDemand(coolant, 0) == 0L, "Non-port must report 0 fluid demand");
        check(nonPort.transferFluid(coolant, 0, 5_000L) == 5_000L, "Non-port must refuse fluid transfer");

        // Item handler forwarding (slots 0=in, 1=out)
        LazyCap<IItemHandler> nonPortCap = HbmCaps.get(nonPort, HbmCap.ITEM_HANDLER, Direction.EAST);
        check(!nonPortCap.isPresent(), "Non-port must not expose item handler");

        LazyCap<IItemHandler> portCap = HbmCaps.get(port, HbmCap.ITEM_HANDLER, Direction.WEST);
        check(portCap.isPresent(), "Port must expose item handler");
        IItemHandler handler = portCap.orElseThrow(IllegalStateException::new);
        check(handler.getSlots() == 2, "Expected 2 automation slots on port, got " + handler.getSlots());

        check(handler.insertItem(0, new ItemStack(ModItems.PWR_FUEL_MEU.get()), false).isEmpty(),
                "Port slot 0 must accept PWR fuel");
        check(!handler.insertItem(0, new ItemStack(Items.IRON_INGOT), false).isEmpty(),
                "Port slot 0 must reject non-fuel items");
        check(handler.extractItem(0, 1, false).isEmpty(),
                "Port slot 0 must reject extraction");
        check(!handler.insertItem(1, new ItemStack(ModItems.PWR_FUEL_MEU_HOT.get()), false).isEmpty(),
                "Port slot 1 must reject insertion");

        controller.getInventory().setStackInSlot(PWRControllerBlockEntity.SLOT_FUEL_OUT,
                new ItemStack(ModItems.PWR_FUEL_MEU_HOT.get()));
        ItemStack extracted = handler.extractItem(1, 1, false);
        check(extracted.getItem() == ModItems.PWR_FUEL_MEU_HOT.get() && extracted.getCount() == 1,
                "Port slot 1 must allow extracting hot fuel, got " + extracted);

        // ROR forwarding
        port.runRORFunction(IRORInfo.PREFIX_FUNCTION + "setrods", new String[] { "75" });
        checkNear(controller.rodTarget, 25.0, 1e-6, "ROR setrods(75) must invert to rodTarget=25");
        check("0".equals(port.provideRORValue(IRORInfo.PREFIX_VALUE + "rods")),
                "ROR val_rods at rodLevel=100 must be 0, got " + port.provideRORValue(IRORInfo.PREFIX_VALUE + "rods"));
        check("5000".equals(port.provideRORValue(IRORInfo.PREFIX_VALUE + "coldbuf")),
                "ROR val_coldbuf must be 5000, got " + port.provideRORValue(IRORInfo.PREFIX_VALUE + "coldbuf"));
        check("".equals(nonPort.provideRORValue(IRORInfo.PREFIX_VALUE + "coldbuf")),
                "Non-port ROR must return empty string");

        controller.typeLoaded = 0;
        controller.amountLoaded = 1;
        controller.progress = 123.0;
        port.runRORFunction(IRORInfo.PREFIX_FUNCTION + "jettison", new String[0]);
        check(controller.typeLoaded == -1 && controller.amountLoaded == 0 && controller.progress == 0.0,
                "ROR jettison must clear loaded fuel and progress");

        helper.succeed();
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 120)
    public static void fissionCoolingAndModeratorParity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);
        preloadCornerChunks(level, fx.controllerPos());

        controller.tanks[0].setTankType(ModFluids.HEAVYWATER.getSource());
        controller.tanks[0].setFill(10_000);
        controller.getInventory().setStackInSlot(PWRControllerBlockEntity.SLOT_FUEL_IN,
                new ItemStack(ModItems.PWR_FUEL_HEU235.get()));
        controller.rodTarget = 0.0;
        controller.rodLevel = 0.0;

        helper.runAfterDelay(10, () -> {
            check(controller.unloadDelay == 0, "Expected unloadDelay=0, got " + controller.unloadDelay);
            check(controller.typeLoaded == PWRFuelType.HEU235.ordinal(),
                    "Expected typeLoaded=HEU235, got " + controller.typeLoaded);
            check(controller.amountLoaded == 1, "Expected amountLoaded=1, got " + controller.amountLoaded);
            check(controller.flux > 20.0 * 1.25,
                    "Expected flux > 25.0 with HEAVYWATER moderator (1.25x), got " + controller.flux);
            check(controller.coreHeat > 0L, "Expected coreHeat > 0, got " + controller.coreHeat);
            check(controller.hullHeat > 0L, "Expected hullHeat > 0 from heat exchanger, got " + controller.hullHeat);
            check(controller.progress > 0.0, "Expected progress > 0, got " + controller.progress);

            // Seed hullHeat past HEAVYWATER step threshold (300 TU / coolingEff 0.05 = 6000 TU) to verify cooling cycle
            controller.hullHeat = 50_000L;
            helper.runAfterDelay(3, () -> {
                check(controller.tanks[0].getFill() < 10_000,
                        "Expected cold coolant consumption, tank0 fill=" + controller.tanks[0].getFill());
                check(controller.tanks[1].getFill() > 0,
                        "Expected hot coolant production, tank1 fill=" + controller.tanks[1].getFill());
                check(controller.tanks[1].getTankType() == ModFluids.HEAVYWATER_HOT.getSource(),
                        "Expected tank1 type=HEAVYWATER_HOT, got " + controller.tanks[1].getTankType());

                // 1.7.10 parity: coolant type MUST stay locked while fuel is loaded
                ItemStack idStack = new ItemStack(ModItems.FLUID_IDENTIFIER.get());
                FluidIdentifierItem.setType(idStack, ModFluids.SODIUM.getSource(), true);
                controller.getInventory().setStackInSlot(PWRControllerBlockEntity.SLOT_FLUID_ID, idStack);

                helper.runAfterDelay(3, () -> {
                    check(controller.tanks[0].getTankType() == ModFluids.HEAVYWATER.getSource(),
                            "Coolant type must stay locked while fuel is loaded, got " + controller.tanks[0].getTankType());

                    // Once fuel is jettisoned, identifier must switch coolant and output tank
                    controller.runRORFunction(IRORInfo.PREFIX_FUNCTION + "jettison", new String[0]);
                    helper.runAfterDelay(3, () -> {
                        check(controller.tanks[0].getTankType() == ModFluids.SODIUM.getSource(),
                                "Coolant type must switch to SODIUM when empty, got " + controller.tanks[0].getTankType());
                        check(controller.tanks[1].getTankType() == ModFluids.SODIUM_HOT.getSource(),
                                "Output coolant must switch to SODIUM_HOT, got " + controller.tanks[1].getTankType());
                        helper.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 100)
    public static void passiveHeatDecay_reachesZeroBelow500TU(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);
        preloadCornerChunks(level, fx.controllerPos());

        controller.tanks[0].setFill(0);
        controller.coreHeat = 500L;
        controller.hullHeat = 500L;

        helper.runAfterDelay(5, () -> {
            check(controller.coreHeat < 500L, "coreHeat stuck at " + controller.coreHeat + " (expected < 500)");
            check(controller.hullHeat < 500L, "hullHeat stuck at " + controller.hullHeat + " (expected < 500)");

            controller.coreHeat = 1L;
            controller.hullHeat = 1L;
            helper.runAfterDelay(2, () -> {
                check(controller.coreHeat == 0L && controller.hullHeat == 0L,
                        "Heat must decay to 0 TU, got core=" + controller.coreHeat + " hull=" + controller.hullHeat);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 80)
    public static void meltdown_placesCoriumAndDestroysController(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);
        preloadCornerChunks(level, fx.controllerPos());

        controller.coreHeat = controller.coreHeatCapacity * 4L;
        controller.hullHeat = controller.coreHeatCapacity * 4L;

        helper.runAfterDelay(3, () -> {
            Block ctrlAt = level.getBlockState(fx.controllerPos()).getBlock();
            Block fuelAt = level.getBlockState(fx.fuelPos()).getBlock();
            check(ctrlAt != ModBlocks.PWR_CONTROLLER.get(),
                    "Controller must be destroyed on meltdown, still " + ctrlAt);
            check(fuelAt == ModBlocks.CORIUM_BLOCK.get(),
                    "Fuel rod position must become CORIUM_BLOCK on meltdown, got " + fuelAt);
            helper.succeed();
        });
    }

    @GameTest(template = "empty3x3x3", batch = BATCH, timeoutTicks = 40)
    public static void blockResistance_matches1710Parity(GameTestHelper helper) {
        checkNear(ModBlocks.PWR_BLOCK.get().getExplosionResistance(), 10.0, 1e-4, "PWR_BLOCK explosion resistance");
        checkNear(ModBlocks.PWR_BLOCK.get().defaultDestroyTime(), 15.0, 1e-4, "PWR_BLOCK hardness");

        Block[] parts = {
                ModBlocks.PWR_CASING.get(),
                ModBlocks.PWR_CHANNEL.get(),
                ModBlocks.PWR_CONTROL.get(),
                ModBlocks.PWR_CONTROLLER.get(),
                ModBlocks.PWR_FUEL.get(),
                ModBlocks.PWR_HEATEX.get(),
                ModBlocks.PWR_HEATSINK.get(),
                ModBlocks.PWR_NEUTRON_SOURCE.get(),
                ModBlocks.PWR_PORT.get(),
                ModBlocks.PWR_REFLECTOR.get()
        };
        for (Block block : parts) {
            checkNear(block.getExplosionResistance(), 10.0, 1e-4, block + " explosion resistance");
            checkNear(block.defaultDestroyTime(), 5.0, 1e-4, block + " hardness");
        }
        helper.succeed();
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 120)
    public static void fluidDuctNetwork_intakeAndExportViaPort(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);
        preloadCornerChunks(level, fx.controllerPos());

        Fluid coolant = ModFluids.COOLANT.getSource();
        Fluid coolantHot = ModFluids.COOLANT_HOT.getSource();

        // Cold intake line: barrel (mode 2=provide) -> duct -> port (west face)
        BlockPos ductInPos = fx.portPos().west();
        BlockPos srcPos = ductInPos.west();
        level.setBlock(ductInPos, ModBlocks.FLUID_DUCT.get().defaultBlockState(), Block.UPDATE_ALL);
        FluidDuctBlockEntity ductIn = (FluidDuctBlockEntity) level.getBlockEntity(ductInPos);
        check(ductIn != null, "Missing FluidDuctBlockEntity at " + ductInPos);
        ductIn.setFluidType(coolant);

        level.setBlock(srcPos, ModBlocks.BARREL_STEEL.get().defaultBlockState(), Block.UPDATE_ALL);
        MachineFluidTankBlockEntity srcBarrel = (MachineFluidTankBlockEntity) level.getBlockEntity(srcPos);
        check(srcBarrel != null, "Missing source barrel BE at " + srcPos);
        srcBarrel.getFluidTank().conform(coolant);
        srcBarrel.getFluidTank().setFill(10_000);
        srcBarrel.setMode((short) 2);

        // Hot export line: port (north face) -> duct -> barrel (mode 0=receive)
        BlockPos ductOutPos = fx.portPos().north();
        BlockPos sinkPos = ductOutPos.north();
        level.setBlock(ductOutPos, ModBlocks.FLUID_DUCT.get().defaultBlockState(), Block.UPDATE_ALL);
        FluidDuctBlockEntity ductOut = (FluidDuctBlockEntity) level.getBlockEntity(ductOutPos);
        check(ductOut != null, "Missing FluidDuctBlockEntity at " + ductOutPos);
        ductOut.setFluidType(coolantHot);

        level.setBlock(sinkPos, ModBlocks.BARREL_STEEL.get().defaultBlockState(), Block.UPDATE_ALL);
        MachineFluidTankBlockEntity sinkBarrel = (MachineFluidTankBlockEntity) level.getBlockEntity(sinkPos);
        check(sinkBarrel != null, "Missing sink barrel BE at " + sinkPos);
        sinkBarrel.getFluidTank().conform(coolantHot);
        sinkBarrel.getFluidTank().setFill(0);
        sinkBarrel.setMode((short) 0);

        // Also place a duct beside non-port casing and verify it does NOT visually connect
        BlockPos ductCasingPos = fx.casingPos().east();
        level.setBlock(ductCasingPos, ModBlocks.FLUID_DUCT.get().defaultBlockState(), Block.UPDATE_ALL);
        FluidDuctBlockEntity ductCasing = (FluidDuctBlockEntity) level.getBlockEntity(ductCasingPos);
        check(ductCasing != null, "Missing FluidDuctBlockEntity at " + ductCasingPos);
        ductCasing.setFluidType(coolant);

        // Force blockstate connection refresh after fluid types are set
        FluidDuctBlock ductBlock = (FluidDuctBlock) ModBlocks.FLUID_DUCT.get();
        level.setBlock(ductInPos, ductBlock.getConnectionState(level, ductInPos), Block.UPDATE_ALL);
        level.setBlock(ductOutPos, ductBlock.getConnectionState(level, ductOutPos), Block.UPDATE_ALL);
        level.setBlock(ductCasingPos, ductBlock.getConnectionState(level, ductCasingPos), Block.UPDATE_ALL);

        check(level.getBlockState(ductInPos).getValue(FluidDuctBlock.EAST),
                "Cold FluidDuct must visually connect to PWR port");
        check(level.getBlockState(ductOutPos).getValue(FluidDuctBlock.SOUTH),
                "Hot FluidDuct must visually connect to PWR port");
        check(!level.getBlockState(ductCasingPos).getValue(FluidDuctBlock.WEST),
                "FluidDuct must NOT visually connect to non-port PWR_BLOCK");

        // Seed hot coolant in controller so tryProvide pushes it out through port -> ductOut -> sinkBarrel
        controller.tanks[1].setFill(4_000);

        helper.runAfterDelay(25, () -> {
            check(controller.tanks[0].getFill() > 0,
                    "Expected cold coolant intake via FluidDuct/FluidNet, got tank0=" + controller.tanks[0].getFill());
            check(sinkBarrel.getFluidTank().getFill() > 0,
                    "Expected hot coolant export via FluidDuct/FluidNet, got sink=" + sinkBarrel.getFluidTank().getFill());
            helper.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 120)
    public static void fuelDepletionAndRayScan_producesHotFuelAndReportsEvent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);
        preloadCornerChunks(level, fx.controllerPos());

        controller.tanks[0].setTankType(ModFluids.HEAVYWATER.getSource());
        controller.tanks[0].setFill(10_000);
        controller.getInventory().setStackInSlot(PWRControllerBlockEntity.SLOT_FUEL_IN,
                new ItemStack(ModItems.PWR_FUEL_HEU235.get()));
        controller.rodTarget = 0.0;
        controller.rodLevel = 0.0;

        helper.runAfterDelay(5, () -> {
            check(controller.amountLoaded == 1 && controller.processTime > 0.0,
                    "Fuel must be loaded and running, amount=" + controller.amountLoaded + " processTime=" + controller.processTime);

            // Verify RayScanEvents contract directly (100-tick boundary report)
            RayScanEvents.reportEvent(level, fx.controllerPos(), RayScanEvents.INFO_NUCLEAR, 200);
            boolean hasNuclear = RayScanEvents.survey(level.dimension(), fx.controllerPos().getX(), fx.controllerPos().getZ())
                    .stream().anyMatch(e -> RayScanEvents.INFO_NUCLEAR.equals(e.info()));
            check(hasNuclear, "RayScanEvents.survey must report INFO_NUCLEAR around active PWR");

            controller.progress = controller.processTime - 1.0;
            helper.runAfterDelay(3, () -> {
                check(controller.amountLoaded == 0 && controller.typeLoaded == -1,
                        "Depleted fuel must clear active slot, amount=" + controller.amountLoaded + " type=" + controller.typeLoaded);
                ItemStack out = controller.getInventory().getStackInSlot(PWRControllerBlockEntity.SLOT_FUEL_OUT);
                check(out.getItem() == ModItems.PWR_FUEL_HEU235_HOT.get() && out.getCount() == 1,
                        "Depleted HEU235 must output PWR_FUEL_HEU235_HOT, got " + out);
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 80)
    public static void invalidCoolantIdentifier_resetsTanksToNone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);
        preloadCornerChunks(level, fx.controllerPos());

        ItemStack idStack = new ItemStack(ModItems.FLUID_IDENTIFIER.get());
        FluidIdentifierItem.setType(idStack, ModFluids.STEAM.getSource(), true);
        controller.getInventory().setStackInSlot(PWRControllerBlockEntity.SLOT_FLUID_ID, idStack);

        helper.runAfterDelay(3, () -> {
            check(controller.tanks[0].getTankType() == ModFluids.NONE.getSource(),
                    "Non-PWR coolant must reset tank0 to NONE, got " + controller.tanks[0].getTankType());
            check(controller.tanks[1].getTankType() == ModFluids.NONE.getSource(),
                    "Non-PWR coolant must reset tank1 to NONE, got " + controller.tanks[1].getTankType());
            helper.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", batch = BATCH, timeoutTicks = 80)
    public static void nbtPersistence_roundTripPreservesState(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ReactorFixture fx = buildStandardReactor(level, helper);
        PWRControllerBlockEntity controller = assembleChecked(level, fx.controllerPos(), Direction.NORTH);

        controller.coreHeat = 123_456L;
        controller.hullHeat = 65_432L;
        controller.rodLevel = 40.0;
        controller.rodTarget = 25.0;
        controller.tanks[0].setTankType(ModFluids.HEAVYWATER.getSource());
        controller.tanks[0].setFill(5_000);
        controller.tanks[1].setTankType(ModFluids.HEAVYWATER_HOT.getSource());
        controller.tanks[1].setFill(2_500);

        CompoundTag saved = BlockHooks.saveWithoutMetadata(controller);
        PWRControllerBlockEntity reloaded = new PWRControllerBlockEntity(fx.controllerPos(), level.getBlockState(fx.controllerPos()));
        BlockHooks.loadCustomOnly(reloaded, saved, level.registryAccess());

        check(reloaded.assembled, "Reloaded PWR must remain assembled");
        check(reloaded.coreHeat == 123_456L, "coreHeat mismatch: " + reloaded.coreHeat);
        check(reloaded.hullHeat == 65_432L, "hullHeat mismatch: " + reloaded.hullHeat);
        check(reloaded.coreHeatCapacity == 10_500_000L, "coreHeatCapacity mismatch: " + reloaded.coreHeatCapacity);
        checkNear(reloaded.rodLevel, 40.0, 1e-6, "rodLevel mismatch");
        checkNear(reloaded.rodTarget, 25.0, 1e-6, "rodTarget mismatch");
        check(reloaded.rodCount == 1, "rodCount mismatch: " + reloaded.rodCount);
        check(reloaded.connections == 1, "connections mismatch: " + reloaded.connections);
        check(reloaded.getPorts().size() == 1, "ports size mismatch: " + reloaded.getPorts().size());
        check(reloaded.getRods().size() == 1, "rods size mismatch: " + reloaded.getRods().size());
        check(reloaded.tanks[0].getFill() == 5_000 && reloaded.tanks[0].getTankType() == ModFluids.HEAVYWATER.getSource(),
                "tank0 mismatch after NBT reload");
        check(reloaded.tanks[1].getFill() == 2_500 && reloaded.tanks[1].getTankType() == ModFluids.HEAVYWATER_HOT.getSource(),
                "tank1 mismatch after NBT reload");
        helper.succeed();
    }
}

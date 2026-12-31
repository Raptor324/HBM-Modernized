package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.machines.pile.GraphitePileBlocks;
import com.hbm_m.blockentity.BaseMachineBlockEntity;
import com.hbm_m.blockentity.machines.AnvilBlockEntity;
import com.hbm_m.item.ModItems;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.platform.ModItemStackHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class BlockPersistenceGameTest {
    @GameTest(template = "empty3x3x3")
    public static void anvilSaveIsReadOnly(GameTestHelper helper) {
        class Probe extends AnvilBlockEntity {
            int changes;

            Probe() {
                super(BlockPos.ZERO, ModBlocks.ANVIL_IRON.get().defaultBlockState());
            }

            @Override
            public void setChanged() {
                changes++;
            }

            CompoundTag snapshot() {
                CompoundTag tag = new CompoundTag();
                writeNbtData(tag, helper.getLevel().registryAccess());
                return tag;
            }
        }
        Probe anvil = new Probe();
        anvil.snapshot();
        if (anvil.changes != 0) helper.fail("Empty anvil dirtied itself during save");
        var slots = anvil.getItemHandler();
        slots.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        slots.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT));
        slots.setStackInSlot(2, new ItemStack(Items.DIAMOND));
        int before = anvil.changes;
        var saved = new ModItemStackHandler.Dummy(3);
        saved.deserialize(anvil.snapshot().getCompound("inventory"), helper.getLevel().registryAccess());
        if (anvil.changes != before || !slots.getStackInSlot(2).is(Items.DIAMOND)
                || !saved.getStackInSlot(2).isEmpty() || saved.getStackInSlot(0).getCount() != 3
                || !saved.getStackInSlot(1).is(Items.GOLD_INGOT)) helper.fail("Anvil snapshot changed inventory or preview");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "persistent_drops")
    public static void chargedBlockDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "drop_test");
        //? if < 1.21.1 {
        var player = net.minecraftforge.common.util.FakePlayerFactory.get(level, profile);
        //?} else {
        /*var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, profile);
        *///?}
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        for (var entry : java.util.List.of(ModBlocks.MACHINE_BATTERY, ModBlocks.MACHINE_BATTERY_LITHIUM,
                ModBlocks.MACHINE_BATTERY_SCHRABIDIUM, ModBlocks.MACHINE_BATTERY_DINEUTRONIUM,
                ModBlocks.CAPACITOR_COPPER, ModBlocks.CAPACITOR_GOLD, ModBlocks.CAPACITOR_NIOBIUM,
                ModBlocks.CAPACITOR_SCHRABIDATE, ModBlocks.CAPACITOR_TANTALIUM)) {
            Block block = entry.get();
            var state = block.defaultBlockState();
            level.setBlock(pos, state, 3);
            var machine = (BaseMachineBlockEntity) level.getBlockEntity(pos);
            machine.setEnergyStored(1234);
            if (!state.canHarvestBlock(level, pos, player)) helper.fail("Cannot harvest " + block);
            if (!player.gameMode.destroyBlock(pos)) helper.fail("Cannot break " + block);
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1),
                    e -> e.isAlive() && e.getItem().is(block.asItem()));
            if (drops.size() != 1 || drops.get(0).getItem().getCount() != 1)
                helper.fail("Expected one " + block + ", got " + drops);
            var stack = drops.get(0).getItem().copy();
            drops.get(0).discard();
            level.setBlock(pos, state, 3);
            block.setPlacedBy(level, pos, state, player, stack);
            long restored = ((BaseMachineBlockEntity) level.getBlockEntity(pos)).getEnergyStored();
            if (restored != 1234) helper.fail(block + " restored " + restored + " HE");
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", batch = "persistent_drops")
    public static void graphiteFuelDrops(GameTestHelper helper) {
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_DRILLED.get(), null);
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_ROD.get(), ModItems.PILE_ROD_BORON.get());
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_DETECTOR.get(), ModItems.PILE_ROD_DETECTOR.get());
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_FUEL.get(), ModItems.PILE_ROD_URANIUM.get());
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_LITHIUM.get(), ModItems.PILE_ROD_LITHIUM.get());
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_SOURCE.get(), ModItems.PILE_ROD_SOURCE.get());
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_PLUTONIUM.get(), ModItems.PILE_ROD_PLUTONIUM.get());
        checkChannel(helper, ModBlocks.BLOCK_GRAPHITE_TRITIUM.get(), ModItems.CELL_TRITIUM.get());
        helper.succeed();
    }

    private static void checkChannel(GameTestHelper helper, Block block, Item insert) {
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var graphite = ModMaterialItems.item(ModMaterials.GRAPHITE, MaterialShape.INGOT);
        for (int meta = 0; meta < 16; meta++) {
            var state = block.defaultBlockState().setValue(GraphitePileBlocks.META, meta);
            var drops = Block.getDrops(state, helper.getLevel(), pos, null);
            var rod = block == ModBlocks.BLOCK_GRAPHITE_FUEL.get() && (meta & 8) != 0 ? ModItems.PILE_ROD_PU239.get() : insert;
            int shells = (meta & 4) == 0 ? 0 : 1;
            if (drops.size() != (rod == null ? 1 : 2) + shells
                    || drops.stream().filter(s -> s.is(graphite)).mapToInt(ItemStack::getCount).sum() != 8
                    || (rod != null && drops.stream().filter(s -> s.is(rod)).mapToInt(ItemStack::getCount).sum() != 1)
                    || drops.stream().filter(s -> s.is(ModItems.SHELL_ALUMINUM.get())).mapToInt(ItemStack::getCount).sum() != shells)
                helper.fail("Unexpected drops for " + state + " " + drops);
        }
    }

    @GameTest(template = "empty5x5x5")
    public static void oilPipeResistsFlow(GameTestHelper helper) {
        var pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, ModBlocks.OIL_PIPE.get());
        helper.setBlock(pos.west().below(), Blocks.STONE);
        helper.setBlock(pos.west(), Blocks.WATER);
        helper.runAfterDelay(25, () -> {
            helper.assertBlockPresent(ModBlocks.OIL_PIPE.get(), pos);
            if (!Block.getDrops(helper.getBlockState(pos), helper.getLevel(), helper.absolutePos(pos), null).isEmpty())
                helper.fail("Oil pipe dropped an item");
            helper.succeed();
        });
    }

    @GameTest(template = "empty5x5x5", timeoutTicks = 220)
    public static void derrickThroughWater(GameTestHelper helper) {
        checkBore(helper, ModBlocks.DERRICK.get(), new BlockPos(2, 4, 2));
    }

    @GameTest(template = "empty15x7x15", timeoutTicks = 220)
    public static void pumpjackThroughWater(GameTestHelper helper) {
        checkBore(helper, ModBlocks.PUMPJACK.get(), new BlockPos(8, 4, 7));
    }

    @GameTest(template = "empty5x5x5", timeoutTicks = 220)
    public static void frackingThroughWaterWithoutSolution(GameTestHelper helper) {
        checkBore(helper, ModBlocks.HYDRAULIC_FRACKINING_TOWER.get(), new BlockPos(2, 4, 2));
    }

    private static void checkBore(GameTestHelper helper, Block machine, BlockPos core) {
        var pipe = ModBlocks.OIL_PIPE.get();
        helper.setBlock(core.below(4), Blocks.BEDROCK);
        helper.setBlock(core.below(3), Blocks.STONE);
        helper.setBlock(core.below(2), Blocks.WATER);
        helper.setBlock(core.below(), pipe);
        helper.setBlock(core, machine);
        var be = (com.hbm_m.blockentity.BaseMachineBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(core));
        long initial = be.getMaxEnergyStored();
        be.setEnergyStored(initial);
        helper.runAfterDelay(160, () -> {
            helper.assertBlockPresent(pipe, core.below());
            helper.assertBlockPresent(pipe, core.below(2));
            helper.assertBlockPresent(pipe, core.below(3));
            helper.assertBlockPresent(Blocks.BEDROCK, core.below(4));
            if (be.getEnergyStored() >= initial) helper.fail("No drilling power consumed");
            if (helper.getLevel().getBlockEntity(helper.absolutePos(core.below(2))) != null)
                helper.fail("Bore pipe created a fluid duct");
            helper.succeed();
        });
    }

    @GameTest(template = "empty15x7x15", timeoutTicks = 120)
    public static void pumpjackFollowsDepletedVein(GameTestHelper helper) {
        var core = new BlockPos(8, 4, 7);
        helper.setBlock(core.below(), ModBlocks.OIL_PIPE.get());
        helper.setBlock(core.below(2), ModBlocks.ORE_OIL_EMPTY.get());
        helper.setBlock(core.below(2).west(), ModBlocks.ORE_OIL.get());
        helper.setBlock(core, ModBlocks.PUMPJACK.get());
        var pump = (com.hbm_m.blockentity.OilDrillBaseBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(core));
        pump.setEnergyStored(pump.getMaxPower());
        helper.succeedWhen(() -> {
            if (pump.tanks[0].getFill() == 0) helper.fail("No oil from connected deposit");
            helper.assertBlockPresent(ModBlocks.ORE_OIL_EMPTY.get(), core.below(2));
        });
    }

    @GameTest(template = "empty5x5x5", timeoutTicks = 100)
    public static void frackingWaitsAtBedrockOil(GameTestHelper helper) {
        var core = new BlockPos(2, 3, 2);
        helper.setBlock(core.below(), ModBlocks.ORE_BEDROCK_OIL.get());
        helper.setBlock(core, ModBlocks.HYDRAULIC_FRACKINING_TOWER.get());
        var tower = (com.hbm_m.blockentity.machines.MachineFrackingTowerBlockEntity)
                helper.getLevel().getBlockEntity(helper.absolutePos(core));
        tower.setEnergyStored(tower.getMaxEnergyStored());
        helper.runAfterDelay(45, () -> {
            helper.assertBlockPresent(ModBlocks.ORE_BEDROCK_OIL.get(), core.below());
            if (tower.getIndicator() != 3 || tower.getOilTank().getFill() != 0)
                helper.fail("Expected no extraction without solution");
            helper.succeed();
        });
    }
}

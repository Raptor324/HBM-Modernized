package com.hbm_m.test;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.ModBlockEntities;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.worldimport.detect.ExternalPortDetector;
import com.hbm_m.worldimport.engine.AtomicFileIo;
import com.hbm_m.worldimport.engine.ImportIoCompat;
import com.hbm_m.worldimport.engine.ImportProgress;
import com.hbm_m.worldimport.engine.ImportState;
import com.hbm_m.worldimport.engine.LeftoversStore;
import com.hbm_m.worldimport.engine.PackedSection;
import com.hbm_m.worldimport.engine.RegionRewriter;
import com.hbm_m.worldimport.engine.WorldImportPipeline;
import com.hbm_m.worldimport.item.ItemStackConverter;
import com.hbm_m.worldimport.machine.MachineConverterRegistry;
import com.hbm_m.worldimport.multiblock.MultiblockFootprintSolver;
import com.hbm_m.worldimport.radiation.RadiationImporter;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Comprehensive verification suite for {@code com.hbm_m.worldimport}:
 * packed sections, strict detector + DataVersion gate + resume, Windows-safe region rewrite,
 * multiblock footprint solver, live BlockEntity round-trip, item/cell conversion,
 * radiation aggregation safety, leftovers store, unknown dimensions, and full synthetic world conversion.
 */
@GameTestHolder(RefStrings.MODID)
@PrefixGameTestTemplate(false)
public final class WorldImportGameTest {

    private WorldImportGameTest() {}

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiEmbeddedInventory(GameTestHelper helper) {
        CompoundTag foreign = new CompoundTag();
        foreign.putString("id", "sample:drawer");
        CompoundTag filter = new CompoundTag();
        filter.putString("id", "hbm:ingot_steel");
        foreign.put("filter", filter);
        CompoundTag stack = filter.copy();
        stack.putInt("Slot", 502);
        stack.putByte("Count", (byte) 19);
        stack.putString("lock", "private");
        ListTag cells = new ListTag();
        cells.add(stack);
        CompoundTag capabilities = new CompoundTag();
        capabilities.put("sample:drawers", cells);
        foreign.put("ForgeCaps", capabilities);
        ListTag leftovers = new ListTag();
        helper.assertTrue(ItemStackConverter.convertEmbeddedStacks(foreign, ImportTables.get(), "drawer", leftovers), "No stack");
        helper.assertTrue("hbm_m:steel_ingot".equals(stack.getString("id")) && stack.getInt("Slot") == 502
                && "private".equals(stack.getString("lock")), "Stack or metadata lost");
        helper.assertTrue(filter.getString("id").equals("hbm:ingot_steel") && leftovers.isEmpty(), "Filter modified");
        helper.assertTrue(!ItemStackConverter.convertEmbeddedStacks(foreign, ImportTables.get(), "drawer", leftovers),
                "Second pass changed inventory");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiMachineCellsAndContents(GameTestHelper helper) {
        ImportTables tables = ImportTables.get();
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", "hbm:machine_fluidtank");
        CompoundTag props = new CompoundTag();
        entry.put("Properties", props);
        props.putString("cell", "true");
        helper.assertTrue("minecraft:air".equals(tables.blocks.convert(entry).targetId()), "proxy became a controller");
        props.putString("cell", "false");
        helper.assertTrue("hbm_m:fluid_tank".equals(tables.blocks.convert(entry).targetId()), "missing controller");
        CompoundTag column = new CompoundTag();
        CompoundTag layer = new CompoundTag();
        column.put("Properties", layer);
        for (String id : new String[]{"rbmk_fuel_rod", "rbmk_fuel_rod_moderated", "rbmk_fuel_rod_reasim",
                "rbmk_fuel_rod_reasim_moderated", "rbmk_control", "rbmk_control_auto", "rbmk_absorber"}) {
            column.putString("Name", "hbm:" + id);
            layer.putString("part", "core");
            String core = tables.blocks.convert(column).targetId();
            helper.assertTrue(core.equals(tables.blocks.targetOf("hbm:" + id)), "Tick routed to filler " + id);
            helper.assertTrue(core.startsWith("hbm_m:rbmk_") && !core.endsWith("_filler"), "Missing core " + id);
            for (String part : new String[]{"middle", "top"}) {
                layer.putString("part", part);
                helper.assertTrue("hbm_m:rbmk_column_filler".equals(tables.blocks.convert(column).targetId()),
                        "Invalid column section " + id + " " + part);
            }
        }
        helper.assertTrue("hbm_m:machine_large_turbine".equals(tables.blocks.targetOf("hbm:machine_large_turbine")),
                "Large turbine mapped to a different footprint");
        for (int amount : new int[]{0, 1, 12345, 256000}) {
            CompoundTag source = new CompoundTag();
            source.putString("id", "hbm:machine_fluidtank");
            source.putString("tank_type", amount == 256000 ? "hbm:oil" : "minecraft:water");
            source.putInt("tank", amount);
            source.putInt("tank_max", 256000);
            CompoundTag converted = MachineConverterRegistry.convert(source, "hbm_m:fluid_tank_be",
                    tables, "tank", new ListTag());
            var tank = new com.hbm_m.platform.ModFluidTank(256000);
            tank.readFromNBT(converted, "tank");
            helper.assertTrue(tank.getFluidAmountMb() == amount, "expected " + amount + " mB, got " + tank.getFluidAmountMb());
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiPackedSectionRoundTrip(GameTestHelper helper) {
        CompoundTag states = new CompoundTag();
        ListTag palette = new ListTag();
        for (int i = 0; i < 18; i++) {
            CompoundTag e = new CompoundTag();
            e.putString("Name", i == 17 ? "minecraft:stone" : "minecraft:block_" + i);
            palette.add(e);
        }
        // Duplicate entry to test deduplication
        CompoundTag dup = new CompoundTag();
        dup.putString("Name", "minecraft:stone");
        palette.add(dup);

        states.put("palette", palette);
        PackedSection section = new PackedSection(states);
        for (int i = 0; i < PackedSection.SIZE; i++) {
            section.index[i] = i % 19;
        }
        section.store(states);

        PackedSection reloaded = new PackedSection(states);
        helper.assertTrue(reloaded.palette.size() == 18, "duplicate palette entry should be merged, got " + reloaded.palette.size());
        for (int i = 0; i < 32; i++) {
            String expected = (i % 19 >= 17) ? "minecraft:stone" : "minecraft:block_" + (i % 19);
            String actual = reloaded.palette.getCompound(reloaded.index[i]).getString("Name");
            helper.assertTrue(expected.equals(actual), "mismatch at " + i + ": " + actual + " != " + expected);
        }

        // Single-entry section omits data array
        CompoundTag singleStates = new CompoundTag();
        ListTag singlePal = new ListTag();
        CompoundTag air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        singlePal.add(air);
        singleStates.put("palette", singlePal);
        PackedSection single = new PackedSection(singleStates);
        single.store(singleStates);
        helper.assertTrue(!singleStates.contains("data"), "single-entry palette must omit data array");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiDetectorStrictnessAndResume(GameTestHelper helper) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("hbm_m_wi_detect");
            int curDv = ImportIoCompat.currentDataVersion();

            // 1. Bare hbm mod without golemcore MUST NOT trigger.
            writeLevelDat(dir, curDv, "hbm");
            ExternalPortDetector.Result bare = ExternalPortDetector.inspect(dir);
            helper.assertTrue(bare.status() == ExternalPortDetector.Status.NONE, "bare hbm mod must be ignored, got " + bare.status());

            // 2. hbm + golemcore MUST trigger DETECTED.
            writeLevelDat(dir, curDv, "hbm", "golemcore");
            ExternalPortDetector.Result ok = ExternalPortDetector.inspect(dir);
            helper.assertTrue(ok.status() == ExternalPortDetector.Status.DETECTED, "hbm+golemcore must detect, got " + ok.status());

            // 3. Wrong DataVersion branch MUST trigger VERSION_MISMATCH.
            int otherDv = curDv < 3600 ? 3955 : 3465;
            writeLevelDat(dir, otherDv, "hbm", "golemcore");
            ExternalPortDetector.Result mm = ExternalPortDetector.inspect(dir);
            helper.assertTrue(mm.status() == ExternalPortDetector.Status.VERSION_MISMATCH, "mismatched DataVersion must block, got " + mm.status());

            // 4. files_running state returns RESUME_NEEDED.
            writeLevelDat(dir, curDv, "hbm", "golemcore");
            ImportState running = ImportState.create(dir, curDv);
            running.setStatus(ImportState.Status.FILES_RUNNING);
            running.save();
            helper.assertTrue(ExternalPortDetector.inspect(dir).status() == ExternalPortDetector.Status.RESUME_NEEDED,
                    "files_running must return RESUME_NEEDED");

            // 5. live_pending / done suppress the prompt.
            running.setStatus(ImportState.Status.LIVE_PENDING);
            running.save();
            helper.assertTrue(ExternalPortDetector.inspect(dir).status() == ExternalPortDetector.Status.NONE,
                    "live_pending must suppress prompt");
            running.setStatus(ImportState.Status.DONE);
            running.save();
            helper.assertTrue(ExternalPortDetector.inspect(dir).status() == ExternalPortDetector.Status.NONE,
                    "done must suppress prompt");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteQuietly(dir);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiRegionRewriterWindowsSafe(GameTestHelper helper) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("hbm_m_wi_region");
            Path regionDir = dir.resolve("region");
            Files.createDirectories(regionDir);
            Path mca = regionDir.resolve("r.0.0.mca");

            CompoundTag chunk = new CompoundTag();
            chunk.putInt("xPos", 0);
            chunk.putInt("zPos", 0);
            chunk.putString("marker", "before");
            writeRegionChunk(mca, new ChunkPos(0, 0), chunk);

            LeftoversStore leftovers = new LeftoversStore(dir);
            int changed = RegionRewriter.rewrite(mca, "test_r00", leftovers, (pos, tag, shard) -> {
                tag.putString("marker", "after");
                return tag;
            });
            helper.assertTrue(changed == 1, "expected 1 changed chunk, got " + changed);

            String[] seen = new String[1];
            RegionRewriter.readOnly(mca, (pos, tag) -> {
                seen[0] = tag.getString("marker");
                return false;
            });
            helper.assertTrue("after".equals(seen[0]), "expected rewritten marker 'after', got " + seen[0]);
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteQuietly(dir);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiMultiblockFootprintSolver(GameTestHelper helper) {
        Block block = ModBlocks.PUMPJACK.get();
        if (!(block instanceof IMultiblockController controller) || controller.getStructureHelper() == null) {
            helper.succeed();
            return;
        }
        MultiblockStructureHelper msh = controller.getStructureHelper();
        BlockPos core = new BlockPos(10, 64, 10);
        Direction expected = Direction.EAST;
        List<Long> cloud = new ArrayList<>();
        for (BlockPos p : msh.getAllPartPositions(core, expected)) {
            if (!p.equals(core)) cloud.add(p.asLong());
        }
        List<Long> northCloud = new ArrayList<>();
        for (BlockPos p : msh.getAllPartPositions(core, Direction.NORTH)) {
            if (!p.equals(core)) northCloud.add(p.asLong());
        }
        helper.assertTrue(!new java.util.HashSet<>(cloud).equals(new java.util.HashSet<>(northCloud)),
                "test multiblock must be asymmetric across EAST and NORTH");
        Direction solved = MultiblockFootprintSolver.solveFacing(msh, core, Direction.NORTH, cloud);
        helper.assertTrue(solved == expected, "expected facing " + expected + ", got " + solved);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiReformerFootprint(GameTestHelper helper) {
        var controller = (IMultiblockController) ModBlocks.CATALYTIC_REFORMER.get();
        var structure = controller.getStructureHelper();
        BlockPos core = new BlockPos(15, 96, 15);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var expected = new java.util.HashSet<BlockPos>();
            for (int y = 0; y <= 6; y++) {
                for (int x = -2; x <= 2; x++) {
                    for (int z = -1; z <= 1; z++) {
                        if (x < 0 && (y > 3 || y == 3 && z < 0)) continue;
                        expected.add(core.relative(facing.getClockWise(), x).relative(facing, -z).above(y));
                    }
                }
            }
            expected.remove(core);
            var actual = new java.util.HashSet<>(structure.getAllPartPositions(core, facing));
            actual.remove(core);
            helper.assertTrue(expected.size() == 84 && expected.equals(actual), "Reformer layout " + facing);
            for (int[] port : controller.getAllPorts(facing)) {
                helper.assertTrue(actual.contains(core.offset(port[0], port[1], port[2])), "Reformer port " + facing);
            }
            var cloud = expected.stream().map(BlockPos::asLong).toList();
            helper.assertTrue(MultiblockFootprintSolver.solveFacing(structure, core, facing.getOpposite(), cloud) == facing,
                    "Reformer rotation " + facing);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiLiveBlockEntityRoundTrip(GameTestHelper helper) {
        ImportTables tables = ImportTables.get();
        ListTag leftovers = new ListTag();

        // Battery: power -> energy, mode remap
        CompoundTag srcBat = new CompoundTag();
        srcBat.putString("id", "hbm:machine_battery");
        srcBat.putInt("x", 0);
        srcBat.putInt("y", 64);
        srcBat.putInt("z", 0);
        srcBat.putLong("power", 123_456L);
        srcBat.putInt("redLow", 0);
        srcBat.putInt("redHigh", 2);
        srcBat.putString("priority", "HIGH");
        CompoundTag dstBat = MachineConverterRegistry.convert(srcBat, "hbm_m:machine_battery_be", tables, "test", leftovers);
        helper.assertTrue(dstBat.getLong("energy") == 123_456L, "battery energy mismatch");
        helper.assertTrue(dstBat.getInt("modeOnNoSignal") == 1, "battery modeOnNoSignal mismatch");
        helper.assertTrue(dstBat.getInt("modeOnSignal") == 2, "battery modeOnSignal mismatch");
        helper.assertTrue(dstBat.getInt("priority") == 2, "battery priority mismatch");

        // Crucible: heat/progress preserved
        CompoundTag srcCruc = new CompoundTag();
        srcCruc.putString("id", "hbm:machine_crucible");
        srcCruc.putInt("heat", 50_000);
        srcCruc.putInt("progress", 12_000);
        CompoundTag dstCruc = MachineConverterRegistry.convert(srcCruc, "hbm_m:crucible_be", tables, "test", leftovers);
        helper.assertTrue(dstCruc.getInt("heat") == 50_000 && dstCruc.getInt("progress") == 12_000, "crucible fields mismatch");

        // Verify live BlockEntity instantiation on server level accepts converted NBT cleanly.
        ServerLevel level = helper.getLevel();
        BlockPos absPos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(absPos, ModBlocks.MACHINE_BATTERY.get().defaultBlockState(), 3);
        BlockEntity be = level.getBlockEntity(absPos);
        helper.assertTrue(be != null, "battery BlockEntity missing");
        CompoundTag liveTag = dstBat.copy();
        liveTag.putInt("x", absPos.getX());
        liveTag.putInt("y", absPos.getY());
        liveTag.putInt("z", absPos.getZ());
        //? if < 1.21.1 {
        be.load(liveTag);
        CompoundTag saved = be.saveWithoutMetadata();
        //?} else {
        /*be.loadWithComponents(liveTag, level.registryAccess());
        CompoundTag saved = be.saveWithoutMetadata(level.registryAccess());
        *///?}
        helper.assertTrue(saved.getLong("energy") == 123_456L, "live round-trip energy mismatch: " + saved.getLong("energy"));
        for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (!(block instanceof com.hbm_m.block.decorations.DoorBlock door)) continue;
            var state = block.defaultBlockState();
            if (!ModBlockEntities.DOOR_ENTITY.get().isValid(state)) continue;
            var loaded = ModBlockEntities.DOOR_ENTITY.get().create(absPos, state);
            helper.assertTrue(loaded != null && door.getDoorDeclId().equals(loaded.getDoorDeclId()),
                    "Wrong factory declaration for " + block);
            CompoundTag stale = new CompoundTag();
            stale.putString("doorDeclId", "large_vehicle_door");
            //? if < 1.21.1 {
            loaded.load(stale);
            //?} else {
            /*loaded.loadWithComponents(stale, level.registryAccess());
            *///?}
            helper.assertTrue(door.getDoorDeclId().equals(loaded.getDoorDeclId()), "Stale door geometry on " + block);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiItemStackAndCellConversion(GameTestHelper helper) {
        ImportTables tables = ImportTables.get();
        ListTag leftovers = new ListTag();

        // hbm:cell with fluid component -> specific hbm_m:cell_deuterium
        CompoundTag cell = new CompoundTag();
        cell.putString("id", "hbm:cell");
        cell.putByte("Count", (byte) 4);
        CompoundTag comps = new CompoundTag();
        comps.putString("hbm:fluid", "hbm:deuterium");
        comps.putInt("hbm:fluid_amount", 1000);
        cell.put("components", comps);
        CompoundTag convCell = ItemStackConverter.convertStack(cell, tables, "test_cell", leftovers);
        helper.assertTrue(convCell != null && "hbm_m:cell_deuterium".equals(convCell.getString("id")),
                "expected hbm_m:cell_deuterium, got " + convCell);

        // Safe alias blacklist MUST exclude hbm:cell
        helper.assertTrue(!tables.safeItemAliases().containsKey("hbm:cell"), "hbm:cell must never be a bare alias");

        // Battery without charge -> 0
        CompoundTag emptyBat = new CompoundTag();
        emptyBat.putString("id", "hbm:battery_redstone");
        emptyBat.putByte("Count", (byte) 1);
        CompoundTag convBat = ItemStackConverter.convertStack(emptyBat, tables, "test_bat", leftovers);
        if (convBat != null) {
            CompoundTag data = extractCustom(convBat);
            helper.assertTrue(data.getLong("energy") == 0L, "empty battery charge must default to 0");
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiRadiationAggregationSafety(GameTestHelper helper) {
        double[][] nasty = {
                {Double.NaN, Double.POSITIVE_INFINITY, -5.0, 0.0, 100.0},
                {0.001, 0.0, 0.0, 0.0}
        };
        float rad = RadiationImporter.aggregatePockets(nasty, 50.0f);
        helper.assertTrue(Float.isFinite(rad), "radiation must be finite");
        helper.assertTrue(rad <= 50.0f, "radiation must clamp to maxRad");
        helper.assertTrue(rad > 0.0f, "valid hot pocket should contribute positive rad");

        // Ensure payload decoder handles valid v1 binary payload.
        ByteBuffer buf = ByteBuffer.allocate(1 + 4 + 4 + 4 + 16);
        buf.put((byte) 1);
        buf.putInt(1);
        buf.putInt(0);
        buf.putInt(2);
        buf.putDouble(10.0);
        buf.putDouble(20.0);
        double[][] decoded = RadiationImporter.decodePayload(buf.array());
        helper.assertTrue(decoded != null && decoded.length == 1 && decoded[0].length == 2, "payload decode failed");
        float agg = RadiationImporter.aggregatePockets(decoded, 100.0f);
        helper.assertTrue(Math.abs(agg - 15.0f) < 0.01f, "expected avg 15.0, got " + agg);
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiLeftoversNoWorldChestsAndClaim(GameTestHelper helper) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("hbm_m_wi_leftovers");
            LeftoversStore store = new LeftoversStore(dir);
            CompoundTag dummyStack = new CompoundTag();
            dummyStack.putString("id", "minecraft:diamond");
            dummyStack.putByte("Count", (byte) 3);
            store.park("stack", "test", "minecraft:diamond", dummyStack);
            store.park("block", "test", "hbm:unknown_block", new CompoundTag());
            store.save();

            LeftoversStore reloaded = new LeftoversStore(dir);
            helper.assertTrue(reloaded.size() == 2, "expected 2 leftovers, got " + reloaded.size());
            helper.assertTrue(reloaded.summaryByKind().getOrDefault("stack", 0) == 1, "missing stack summary");
            List<CompoundTag> drained = reloaded.drainStacks(10);
            helper.assertTrue(drained.size() == 1 && reloaded.size() == 1, "drainStacks count mismatch");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteQuietly(dir);
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x3", timeoutTicks = 40)
    public static void wiSyntheticFullWorldConversion(GameTestHelper helper) {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("hbm_m_wi_full");
            int curDv = ImportIoCompat.currentDataVersion();
            writeLevelDat(dir, curDv, "hbm", "golemcore");

            // Overworld region with a battery block + BE + unknown block (must NOT become chest!)
            Path regionDir = dir.resolve("region");
            Files.createDirectories(regionDir);
            CompoundTag chunk = createSyntheticChunk(0, 0);
            writeRegionChunk(regionDir.resolve("r.0.0.mca"), new ChunkPos(0, 0), chunk);

            // Unknown addon dimension must not crash.
            Path moonDir = dir.resolve("dimensions").resolve("custom_addon").resolve("moon").resolve("region");
            Files.createDirectories(moonDir);
            writeRegionChunk(moonDir.resolve("r.0.0.mca"), new ChunkPos(0, 0), createSyntheticChunk(0, 0));

            // Multiblock core index
            Path dataDir = dir.resolve("data");
            Files.createDirectories(dataDir);
            CompoundTag idxRoot = new CompoundTag();
            CompoundTag idxData = new CompoundTag();
            idxData.put("entries", new LongArrayTag(new long[]{BlockPos.asLong(1, 64, 0), BlockPos.asLong(0, 64, 0)}));
            idxRoot.put("data", idxData);
            AtomicFileIo.writeCompressedAtomic(dataDir.resolve("hbm_multiblock_core_index.dat"), idxRoot);

            // Radiation sidecar
            Path radDir = dir.resolve("hbm_radiation");
            Files.createDirectories(radDir);
            ByteBuffer radBuf = ByteBuffer.allocate(1 + 4 + 4 + 4 + 8);
            radBuf.put((byte) 1).putInt(1).putInt(0).putInt(1).putDouble(12.5);
            CompoundTag radChunk = new CompoundTag();
            radChunk.putByteArray("p", radBuf.array());
            writeRegionChunk(radDir.resolve("r.0.0.mca"), new ChunkPos(0, 0), radChunk);

            // Satellites
            CompoundTag satRoot = new CompoundTag();
            CompoundTag satData = new CompoundTag();
            ListTag sats = new ListTag();
            CompoundTag satEntry = new CompoundTag();
            satEntry.putInt("freq", 42);
            CompoundTag satInner = new CompoundTag();
            satInner.putString("type", "horizons");
            satInner.putBoolean("used", false);
            satEntry.put("sat", satInner);
            sats.add(satEntry);
            satData.put("sats", sats);
            satRoot.put("data", satData);
            AtomicFileIo.writeCompressedAtomic(dataDir.resolve("hbm_satellites.dat"), satRoot);

            // Run full FILES phase
            ImportProgress progress = new ImportProgress();
            boolean ok = WorldImportPipeline.runFilesPhase(dir, progress);
            helper.assertTrue(ok, "FILES phase should succeed");

            ImportState state = ImportState.read(dir);
            helper.assertTrue(state != null && state.status() == ImportState.Status.LIVE_PENDING,
                    "state should transition to live_pending");

            // Verify converted chunk has NO minecraft:chest spawned for unknown block, and has converted BE + radiation
            CompoundTag[] converted = new CompoundTag[1];
            RegionRewriter.readOnly(regionDir.resolve("r.0.0.mca"), (pos, tag) -> {
                converted[0] = tag;
                return false;
            });
            helper.assertTrue(converted[0] != null, "converted chunk missing");
            ListTag bes = converted[0].getList("block_entities", Tag.TAG_COMPOUND);
            helper.assertTrue(bes.size() == 1 && "hbm_m:machine_battery_be".equals(bes.getCompound(0).getString("id")),
                    "expected 1 converted battery BE, got " + bes);
            helper.assertTrue(bes.getCompound(0).getLong("energy") == 999L, "battery energy lost");

            LeftoversStore leftovers = new LeftoversStore(dir);
            helper.assertTrue(leftovers.size() >= 1, "unknown block should be parked in leftovers.dat");
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            deleteQuietly(dir);
        }
        helper.succeed();
    }

    private static CompoundTag createSyntheticChunk(int cx, int cz) {
        CompoundTag chunk = new CompoundTag();
        chunk.putInt("xPos", cx);
        chunk.putInt("zPos", cz);

        ListTag sections = new ListTag();
        CompoundTag sec = new CompoundTag();
        sec.putByte("Y", (byte) 4);
        CompoundTag states = new CompoundTag();
        ListTag pal = new ListTag();
        CompoundTag air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        CompoundTag bat = new CompoundTag();
        bat.putString("Name", "hbm:machine_battery");
        CompoundTag unk = new CompoundTag();
        unk.putString("Name", "hbm:nonexistent_port_only_block");
        pal.add(air);
        pal.add(bat);
        pal.add(unk);
        states.put("palette", pal);
        PackedSection ps = new PackedSection(states);
        ps.index[PackedSection.indexOf(0, 0, 0)] = 1;
        ps.index[PackedSection.indexOf(2, 0, 0)] = 2;
        ps.store(states);
        sec.put("block_states", states);
        sections.add(sec);
        chunk.put("sections", sections);

        ListTag bes = new ListTag();
        CompoundTag be = new CompoundTag();
        be.putString("id", "hbm:machine_battery");
        be.putInt("x", cx * 16);
        be.putInt("y", 64);
        be.putInt("z", cz * 16);
        be.putLong("power", 999L);
        bes.add(be);
        chunk.put("block_entities", bes);
        return chunk;
    }

    private static CompoundTag extractCustom(CompoundTag stackTag) {
        if (stackTag.contains("tag", Tag.TAG_COMPOUND)) {
            return stackTag.getCompound("tag");
        }
        return stackTag.getCompound("components").getCompound("minecraft:custom_data");
    }

    private static void writeLevelDat(Path dir, int dataVersion, String... modIds) throws IOException {
        CompoundTag root = new CompoundTag();
        CompoundTag data = new CompoundTag();
        data.putInt("DataVersion", dataVersion);
        root.put("Data", data);
        CompoundTag fml = new CompoundTag();
        ListTag mods = new ListTag();
        for (String id : modIds) {
            CompoundTag m = new CompoundTag();
            m.putString("ModId", id);
            m.putString("ModVersion", "1.0.0");
            mods.add(m);
        }
        fml.put("LoadingModList", mods);
        root.put("fml", fml);
        AtomicFileIo.writeCompressedAtomic(dir.resolve("level.dat"), root);
    }

    private static void writeRegionChunk(Path mca, ChunkPos pos, CompoundTag tag) throws IOException {
        Files.createDirectories(mca.getParent());
        try (RegionFile rf = ImportIoCompat.openRegionFile(mca, mca.getParent(), RegionFileVersion.VERSION_DEFLATE, false);
             DataOutputStream dos = rf.getChunkDataOutputStream(pos)) {
            NbtIo.write(tag, dos);
        }
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}

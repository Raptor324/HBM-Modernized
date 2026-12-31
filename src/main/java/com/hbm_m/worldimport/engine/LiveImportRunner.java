package com.hbm_m.worldimport.engine;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.block.rail.RailDummyableBlock;
import com.hbm_m.block.machines.MachineCraneSplitterBlock;
import com.hbm_m.block.machines.rbmk.RBMKAutoloaderBlock;
import com.hbm_m.interfaces.IMultiblockController;
import net.minecraft.core.registries.BuiltInRegistries;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.hbm_m.satellite.SatelliteHorizons;
import com.hbm_m.satellite.SatelliteManager;
import com.hbm_m.worldimport.api.WorldImportExtension;
import com.hbm_m.worldimport.api.WorldImportExtensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Executes the {@code LIVE} phase in small server-tick slices (<= 25 ms per tick)
 * after the world starts when {@link ImportState.Status#LIVE_PENDING} is active.
 */
public final class LiveImportRunner {

    private static final long TICK_BUDGET_NANOS = 25_000_000L;

    private static Path activeWorldDir;
    private static ImportState activeState;
    private static final Deque<CompoundTag> queue = new ArrayDeque<>();
    private static final Set<ServerLevel> touchedLevels = new HashSet<>();
    private static int multiblocksRebuilt;
    private static int cellsBlocked;
    private static int satellitesImported;

    private LiveImportRunner() {}

    public static void onServerStarted(MinecraftServer server) {
        clear();
        Path worldDir = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        try {
            ImportState state = ImportState.read(worldDir);
            if (state == null || state.status() != ImportState.Status.LIVE_PENDING) {
                return;
            }
            activeWorldDir = worldDir;
            activeState = state;
            CompoundTag liveRoot = AtomicFileIo.readCompressedOrNull(worldDir.resolve(WorldImportPipeline.LIVE_QUEUE_FILE));
            if (liveRoot != null) {
                ListTag records = liveRoot.getList("records", Tag.TAG_COMPOUND);
                for (int i = 0; i < records.size(); i++) {
                    queue.add(records.getCompound(i));
                }
            }
            MainRegistry.LOGGER.info("World import LIVE phase queued {} record(s).", queue.size());
        } catch (IOException e) {
            MainRegistry.LOGGER.error("Failed to start world import LIVE phase", e);
        }
    }

    public static void onServerTick(MinecraftServer server) {
        if (activeState == null || activeWorldDir == null) return;
        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        boolean first = true;
        while (!queue.isEmpty()) {
            if (!first && System.nanoTime() > deadline) {
                return;
            }
            first = false;
            CompoundTag rec = queue.poll();
            if (rec == null) continue;
            applyRecord(server, rec);
        }
        finish(server);
    }

    public static void onServerStopped() {
        clear();
    }

    // Direct region writes bypass onPlace and setPlacedBy. Never replace fluids or neighbours.
    private static boolean restorePart(ServerLevel level, BlockPos pos, BlockState part) {
        BlockState current = level.getBlockState(pos);
        if (current.equals(part)) return true;
        if (current.isAir() && level.setBlock(pos, part, 3)) return true;
        cellsBlocked++;
        return false;
    }

    private static void restoreRail(ServerLevel level, BlockPos core, BlockState state, long[] cells) {
        // Grow outwards so every dummy points to an already connected neighbour.
        // Never bridge an obstruction or copy switch entities into the dummy cells.
        Set<BlockPos> pending = new HashSet<>();
        for (long cell : cells) pending.add(BlockPos.of(cell));
        pending.remove(core);
        Deque<BlockPos> connected = new ArrayDeque<>();
        connected.add(core);
        while (!connected.isEmpty()) {
            BlockPos parent = connected.removeFirst();
            for (Direction side : Direction.values()) {
                BlockPos pos = parent.relative(side);
                if (!pending.remove(pos)) continue;
                if (restorePart(level, pos, state.setValue(RailDummyableBlock.META, side.get3DDataValue()))) {
                    connected.addLast(pos);
                }
            }
        }
        cellsBlocked += pending.size();
        multiblocksRebuilt++;
    }

    private static void applyRecord(MinecraftServer server, CompoundTag rec) {
        String kind = rec.getString("kind");
        String dimId = rec.getString("dim");
        ServerLevel level = resolveLevel(server, dimId);
        if (level == null) return;
        touchedLevels.add(level);

        try {
            switch (kind) {
                case "rebuild_multiblock" -> {
                    BlockPos corePos = BlockPos.of(rec.getLong("pos"));
                    BlockState coreState = level.getBlockState(corePos);
                    if (coreState.getBlock() instanceof RailDummyableBlock) {
                        if (coreState.getValue(RailDummyableBlock.META) >= 12) {
                            restoreRail(level, corePos, coreState, rec.getLongArray("railCells"));
                        }
                    } else if (coreState.getBlock() instanceof MachineCraneSplitterBlock) {
                        if (coreState.getValue(MachineCraneSplitterBlock.HALF) != MachineCraneSplitterBlock.Half.LEFT) return;
                        Direction side = MachineCraneSplitterBlock.rightSide(coreState.getValue(MachineCraneSplitterBlock.FACING));
                        if (restorePart(level, corePos.relative(side), coreState.setValue(MachineCraneSplitterBlock.HALF,
                                MachineCraneSplitterBlock.Half.RIGHT))) multiblocksRebuilt++;
                    } else if (coreState.getBlock() instanceof RBMKAutoloaderBlock) {
                        BlockState filler = ModBlocks.RBMK_COLUMN_FILLER.get().defaultBlockState();
                        for (int i = 1; i <= RBMKAutoloaderBlock.FILLERS; i++) {
                            if (!restorePart(level, corePos.above(i), filler)) return;
                        }
                        multiblocksRebuilt++;
                    } else if (coreState.getBlock() instanceof IMultiblockController controller) {
                        MultiblockStructureHelper helper = controller.getStructureHelper();
                        if (helper != null) {
                            Direction facing = coreState.hasProperty(HorizontalDirectionalBlock.FACING)
                                    ? coreState.getValue(HorizontalDirectionalBlock.FACING)
                                    : Direction.NORTH;
                            int[] counts = helper.placeStructureForImport(level, corePos, facing, controller);
                            multiblocksRebuilt++;
                            cellsBlocked += counts[1];
                            if ("space_m:hydrobay".equals(BuiltInRegistries.BLOCK.getKey(coreState.getBlock()).toString())) {
                                ResourceLocation key = ResourceLocation.tryParse("space_m:dummy_beam");
                                if (BuiltInRegistries.BLOCK.containsKey(key)) {
                                    var beam = BuiltInRegistries.BLOCK.get(key);
                                    for (Direction side : new Direction[] {facing.getClockWise(), facing.getCounterClockWise()}) {
                                        BlockPos lamp = corePos.above(2).relative(side);
                                        if (!level.getBlockState(lamp).is(beam)) restorePart(level, lamp, beam.defaultBlockState());
                                    }
                                }
                            }
                        }
                    }
                }
                case "satellite" -> {
                    int freq = rec.getInt("freq");
                    boolean used = rec.getBoolean("used");
                    SatelliteHorizons sat = new SatelliteHorizons();
                    CompoundTag satData = new CompoundTag();
                    satData.putBoolean("used", used);
                    sat.readFromNBT(satData);
                    SatelliteManager mgr = SatelliteManager.get(level);
                    mgr.all().put(freq, sat);
                    mgr.setDirty();
                    satellitesImported++;
                }
                default -> {
                    for (WorldImportExtension ext : WorldImportExtensions.all()) {
                        if (ext.onLiveRecord(level, kind, rec)) break;
                    }
                }
            }
        } catch (RuntimeException e) {
            MainRegistry.LOGGER.warn("World import LIVE record {} failed in {}: {}", kind, dimId, e.toString());
        }
    }

    private static void finish(MinecraftServer server) {
        try {
            for (ServerLevel lvl : touchedLevels) {
                lvl.save(null, true, false);
            }
            activeState.markStepDone("live@1");
            activeState.setStatus(ImportState.Status.DONE);
            activeState.save();
            Files.deleteIfExists(activeWorldDir.resolve(WorldImportPipeline.LIVE_QUEUE_FILE));
            Component msg = Component.translatable(
                    "commands.hbm_m.import.live_done",
                    multiblocksRebuilt, cellsBlocked, satellitesImported
            );
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.hasPermissions(2)) {
                    player.sendSystemMessage(msg);
                }
            }
            MainRegistry.LOGGER.info("World import LIVE phase done: multiblocks={}, blockedCells={}, satellites={}",
                    multiblocksRebuilt, cellsBlocked, satellitesImported);
        } catch (IOException e) {
            MainRegistry.LOGGER.error("Failed to finalize world import LIVE phase", e);
        } finally {
            clear();
        }
    }

    private static ServerLevel resolveLevel(MinecraftServer server, String dimId) {
        ResourceLocation rl = ResourceLocation.tryParse(dimId);
        if (rl == null) return server.overworld();
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, rl);
        return server.getLevel(key);
    }

    private static void clear() {
        activeWorldDir = null;
        activeState = null;
        queue.clear();
        touchedLevels.clear();
        multiblocksRebuilt = 0;
        cellsBlocked = 0;
        satellitesImported = 0;
    }
}

package com.hbm_m.worldimport.engine;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.worldimport.chunk.ChunkConverter;
import com.hbm_m.worldimport.chunk.EntityAndPlayerConverter;
import com.hbm_m.worldimport.chunk.PlayerJsonConverter;
import com.hbm_m.worldimport.chunk.SavedDataConverter;
import com.hbm_m.worldimport.detect.ExternalPortDetector;
import com.hbm_m.worldimport.multiblock.SourceMultiblockIndexReader;
import com.hbm_m.worldimport.radiation.RadiationImporter;
import com.hbm_m.worldimport.table.ImportTables;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Orchestrates the pure NBT-to-NBT {@code FILES} phase across all dimensions, players,
 * stats/advancements, and saved data.
 * <p>Never creates {@code BlockEntity}, never accesses {@code ServerLevel} or {@code HolderLookup.Provider}.
 */
public final class WorldImportPipeline {

    public static final String LIVE_QUEUE_FILE = "data/hbm_m_import_live.dat";
    private static final String STEP_REGIONS = "regions@1";
    private static final String STEP_ENTITIES = "entities@1";
    private static final String STEP_PLAYERS = "players@1";

    private WorldImportPipeline() {}

    /**
     * Executes (or resumes) the FILES phase for {@code worldDir}.
     *
     * @return {@code true} if finished cleanly and transitioned to {@code live_pending};
     *         {@code false} if cancelled (state remains {@code files_running} for resume).
     */
    public static boolean runFilesPhase(Path worldDir, ImportProgress progress) throws IOException {
        ImportTables tables = ImportTables.get();
        ImportJournal journal = new ImportJournal(worldDir);
        LeftoversStore leftovers = new LeftoversStore(worldDir);

        ImportState state = ImportState.read(worldDir);
        if (state == null) {
            int dv = ExternalPortDetector.readWorldDataVersion(worldDir);
            state = ImportState.create(worldDir, dv);
        }
        state.setStatus(ImportState.Status.FILES_RUNNING);
        state.save();

        ListTag liveQueue = loadExistingLiveQueue(worldDir);

        try {
            progress.setPhase("scanning");
            Map<String, Path> dims = DimensionScanner.scanAll(worldDir);
            SpaceImportPlan.migrate(worldDir, dims);
            dims = DimensionScanner.scanAll(worldDir);
            int totalRegions = 0;
            for (Map.Entry<String, Path> e : dims.entrySet()) {
                int rCount = DimensionScanner.regionFiles(e.getValue().resolve("region")).size();
                int eCount = DimensionScanner.regionFiles(e.getValue().resolve("entities")).size();
                totalRegions += rCount + eCount;
                progress.dimension(e.getKey()).total.set(rCount + eCount);
            }
            progress.regionsTotal.set(totalRegions);

            // 1. Regions + entities per dimension
            for (Map.Entry<String, Path> e : dims.entrySet()) {
                if (progress.isCancelled()) return savePaused(state, journal, liveQueue, worldDir, leftovers);
                String dimId = e.getKey();
                Path dimDir = e.getValue();
                ImportProgress.DimProgress dp = progress.dimension(dimId);

                progress.setPhase("index:" + dimId);
                Map<Long, List<Long>> cellsByCore = SourceMultiblockIndexReader.read(dimDir);
                Map<Long, Float> radByChunk = RadiationImporter.loadDimensionRadiation(dimDir);

                progress.setPhase("regions:" + dimId);
                for (Path file : DimensionScanner.regionFiles(dimDir.resolve("region"))) {
                    if (progress.isCancelled()) return savePaused(state, journal, liveQueue, worldDir, leftovers);
                    if (!journal.isDone(STEP_REGIONS, file)) {
                        String unitName = "terrain_" + dimId + "_" + file.getFileName();
                        RegionRewriter.rewrite(file, unitName, leftovers, (pos, chunk, shard) ->
                                ChunkConverter.convertChunk(dimId, chunk, tables, cellsByCore, radByChunk, liveQueue, shard, progress));
                        journal.markDone(STEP_REGIONS, file);
                    }
                    dp.done.incrementAndGet();
                    progress.regionsDone.incrementAndGet();
                }

                progress.setPhase("entities:" + dimId);
                for (Path file : DimensionScanner.regionFiles(dimDir.resolve("entities"))) {
                    if (progress.isCancelled()) return savePaused(state, journal, liveQueue, worldDir, leftovers);
                    if (!journal.isDone(STEP_ENTITIES, file)) {
                        String unitName = "entities_" + dimId + "_" + file.getFileName();
                        RegionRewriter.rewrite(file, unitName, leftovers, (pos, chunk, shard) -> {
                            ListTag ents = chunk.getList("Entities", Tag.TAG_COMPOUND);
                            boolean space = SpaceImportPlan.enabled() && SpaceDataConverter.rewrite(ents);
                            if (ents.isEmpty() || (!space && !ChunkConverter.mentionsSource(ents))) return null;
                            EntityAndPlayerConverter.convertEntityList(ents, tables, dimId + " entities " + file.getFileName(), shard);
                            return chunk;
                        });
                        journal.markDone(STEP_ENTITIES, file);
                    }
                    dp.done.incrementAndGet();
                    progress.regionsDone.incrementAndGet();
                }
            }

            // 2. Players & level.dat host player
            if (progress.isCancelled()) return savePaused(state, journal, liveQueue, worldDir, leftovers);
            progress.setPhase("players");
            convertPlayers(worldDir, tables, journal, leftovers);

            // 3. Stats & advancements JSON
            if (progress.isCancelled()) return savePaused(state, journal, liveQueue, worldDir, leftovers);
            progress.setPhase("stats");
            PlayerJsonConverter.convertAll(worldDir, tables, journal, leftovers);

            // 4. Saved data per dimension
            if (progress.isCancelled()) return savePaused(state, journal, liveQueue, worldDir, leftovers);
            progress.setPhase("saveddata");
            for (Map.Entry<String, Path> e : dims.entrySet()) {
                SavedDataConverter.convertDimension(e.getKey(), e.getValue(), journal, liveQueue, leftovers);
            }

            // 5. Commit live queue, merge leftovers shards, transition state -> LIVE_PENDING
            saveLiveQueue(worldDir, liveQueue);
            leftovers.mergeShardsAndSave();
            progress.leftoversParked.set(leftovers.size());
            journal.flush();

            state.markStepDone("files@1");
            state.setStatus(ImportState.Status.LIVE_PENDING);
            state.save();
            SpaceImportPlan.finish(worldDir);
            progress.setPhase("done");
            progress.finished.set(true);
            MainRegistry.LOGGER.info("World import FILES phase finished for {} (chunks={}, machines={}, leftovers={}, liveQueue={})",
                    worldDir, progress.chunksConverted.get(), progress.machinesConverted.get(),
                    leftovers.size(), liveQueue.size());
            return true;
        } catch (IOException | RuntimeException ex) {
            progress.error = ex.getMessage() != null ? ex.getMessage() : ex.toString();
            try {
                journal.flush();
                saveLiveQueue(worldDir, liveQueue);
                leftovers.mergeShardsAndSave();
                state.save();
            } catch (IOException ignored) {
            }
            if (ex instanceof IOException io) throw io;
            throw ex;
        }
    }

    private static boolean savePaused(
            ImportState state,
            ImportJournal journal,
            ListTag liveQueue,
            Path worldDir,
            LeftoversStore leftovers
    ) throws IOException {
        saveLiveQueue(worldDir, liveQueue);
        leftovers.mergeShardsAndSave();
        journal.flush();
        state.setStatus(ImportState.Status.FILES_RUNNING);
        state.save();
        return false;
    }

    private static void convertPlayers(Path worldDir, ImportTables tables, ImportJournal journal, LeftoversStore leftovers) throws IOException {
        Path playerData = worldDir.resolve("playerdata");
        if (Files.isDirectory(playerData)) {
            List<Path> files;
            try (Stream<Path> s = Files.list(playerData)) {
                files = s.filter(p -> {
                    String n = p.getFileName().toString();
                    return n.endsWith(".dat") || n.endsWith(".dat_old");
                }).sorted().toList();
            }
            for (Path file : files) {
                if (journal.isDone(STEP_PLAYERS, file)) continue;
                CompoundTag player = AtomicFileIo.readCompressedOrNull(file);
                if (player != null) {
                    ListTag shard = new ListTag();
                    if (SpaceImportPlan.enabled()) SpaceDataConverter.rewrite(player);
                    EntityAndPlayerConverter.convertPlayer(player, tables, "player " + file.getFileName(), shard);
                    leftovers.parkAll(shard);
                    AtomicFileIo.writeCompressedAtomic(file, player);
                }
                journal.markDone(STEP_PLAYERS, file);
            }
        }

        Path levelDat = worldDir.resolve("level.dat");
        if (!journal.isDone(STEP_PLAYERS, levelDat) && Files.isRegularFile(levelDat)) {
            CompoundTag root = AtomicFileIo.readCompressedOrNull(levelDat);
            if (root != null && root.getCompound("Data").contains("Player", Tag.TAG_COMPOUND)) {
                ListTag shard = new ListTag();
                EntityAndPlayerConverter.convertPlayer(root.getCompound("Data").getCompound("Player"), tables, "level.dat player", shard);
                leftovers.parkAll(shard);
                AtomicFileIo.writeCompressedAtomic(levelDat, root);
            }
            journal.markDone(STEP_PLAYERS, levelDat);
        }
    }

    private static ListTag loadExistingLiveQueue(Path worldDir) throws IOException {
        CompoundTag root = AtomicFileIo.readCompressedOrNull(worldDir.resolve(LIVE_QUEUE_FILE));
        return root == null ? new ListTag() : root.getList("records", Tag.TAG_COMPOUND).copy();
    }

    private static void saveLiveQueue(Path worldDir, ListTag liveQueue) throws IOException {
        if (liveQueue.isEmpty()) return;
        CompoundTag root = new CompoundTag();
        root.put("records", liveQueue);
        AtomicFileIo.writeCompressedAtomic(worldDir.resolve(LIVE_QUEUE_FILE), root);
    }
}

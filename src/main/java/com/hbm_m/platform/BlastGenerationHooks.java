package com.hbm_m.platform;

import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.ChunkPos;

/** Generation requests on the server thread, without managedBlock or UNKNOWN tickets. */
public final class BlastGenerationHooks {
    private BlastGenerationHooks() {}

    // In 1.21.1 vanilla last uses this lazily recreated cache in applyCarvers.
    private static final java.lang.reflect.Field NOISE_CACHE = noiseField();

    private static java.lang.reflect.Field noiseField() {
        //? if neoforge && <26.1 {
        /*var mods = net.neoforged.fml.ModList.get();
        if (mods != null && !mods.isLoaded("moonrise") && !mods.isLoaded("c2me")
                && !mods.isLoaded("terrablender") && !Boolean.getBoolean("hbm.mk5KeepNoise")) {
            try {
                var field = ChunkAccess.class.getDeclaredField("noiseChunk");
                if (field.getType() == net.minecraft.world.level.levelgen.NoiseChunk.class
                        && field.trySetAccessible()) return field;
            } catch (ReflectiveOperationException | SecurityException ignored) {
                // A missing field disables the experiment.
            }
        }
        *///?}
        return null;
    }

    public static boolean releaseNoiseCache(ServerLevel level, net.minecraft.world.level.chunk.ProtoChunk chunk) {
        if (NOISE_CACHE == null || !level.getServer().isSameThread()) return false;
        //? if neoforge && <26.1 {
        /*var generator = level.getChunkSource().getGenerator();
        if (chunk.getClass() != net.minecraft.world.level.chunk.ProtoChunk.class
                || generator.getClass() != net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class
                || !((net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator) generator).generatorSettings()
                        .is(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD)) return false;
        *///?}
        if (!com.hbm_m.explosion.W1ProtoCarver.exclusive(level, chunk)) return false;
        try {
            if (NOISE_CACHE.get(chunk) == null) return false;
            NOISE_CACHE.set(chunk, null);
            return true;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** Read-only terrain for DH workers. No live section, tick list or block entity escapes. */
    public static net.minecraft.world.level.chunk.ProtoChunk lodSnapshot(ServerLevel level, ChunkAccess source) {
        var sections = source.getSections().clone();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            //? if >=26.1 {
            /*sections[i] = section.copy();
            *///?} else {
            // Vanilla biome palettes support a deep copy. Keep the read-only interface fallback.
            if (section.getBiomes() instanceof net.minecraft.world.level.chunk.PalettedContainer<?> palette) {
                @SuppressWarnings("unchecked")
                var copied = (net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>) palette.copy();
                sections[i] = new net.minecraft.world.level.chunk.LevelChunkSection(section.getStates().copy(), copied);
                continue;
            }
            var biomes = section.getBiomes().recreate();
            for (int k = 0; k < 64; k++) {
                int x = k & 3, y = k >> 4, z = (k >> 2) & 3;
                biomes.getAndSetUnchecked(x, y, z, section.getBiomes().get(x, y, z));
            }
            sections[i] = new net.minecraft.world.level.chunk.LevelChunkSection(section.getStates().copy(), biomes);
            //?}
        }
        var copy = new net.minecraft.world.level.chunk.ProtoChunk(source.getPos(),
                net.minecraft.world.level.chunk.UpgradeData.EMPTY, sections,
                new net.minecraft.world.ticks.ProtoChunkTicks<>(), new net.minecraft.world.ticks.ProtoChunkTicks<>(),
                level,
                //? if >=26.1 {
                /*level.palettedContainerFactory(),
                *///?} else {
                level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME),
                //?}
                null);
        //? if forge {
        copy.setStatus(net.minecraft.world.level.chunk.ChunkStatus.FEATURES);
        //?} else {
        /*copy.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES);
        *///?}
        for (var entry : source.getHeightmaps())
            copy.setHeightmap(entry.getKey(), entry.getValue().getRawData().clone());
        return copy;
    }

    public static boolean unloadBacklog(ServerLevel level) {
        //? if neoforge && <26.1 {
        /*return ((com.hbm_m.mixin.ChunkMapAccessor) level.getChunkSource().chunkMap)
                .hbm$pendingUnloads().size() >= 256;
        *///?} else {
        return false;
        //?}
    }

    public static boolean enabled() {
        return Boolean.parseBoolean(System.getProperty("hbm.mk5W1", "true"));
    }

    public static void flushGeneration(ServerLevel level) {
        //? if neoforge {
        /*level.getChunkSource().chunkMap.runGenerationTasks();
        *///?}
    }

    public static void removeCarvedEntities(net.minecraft.world.level.chunk.ProtoChunk chunk, int minY,
                                            java.util.BitSet mask) {
        chunk.getEntities().removeIf(tag -> {
            var pos = tag.getList("Pos", net.minecraft.nbt.Tag.TAG_DOUBLE);
            if (pos.size() != 3) return false;
            int x = net.minecraft.util.Mth.floor(pos.getDouble(0));
            int y = net.minecraft.util.Mth.floor(pos.getDouble(1)) - minY;
            int z = net.minecraft.util.Mth.floor(pos.getDouble(2));
            return y >= 0 && y < chunk.getSections().length * 16
                    && ChunkPos.asLong(x >> 4, z >> 4) == chunk.getPos().toLong()
                    && mask.get(com.hbm_m.explosion.W1ProtoCarver.index(x, y, z));
        });
    }

    /** Test fixture for pending NBT and packed postprocessing, including otherwise empty terrain. */
    public static void seedPending(net.minecraft.world.level.chunk.ProtoChunk chunk, net.minecraft.core.BlockPos pos) {
        //? if <26.1 {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("id", "DUMMY");
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        chunk.setBlockEntityNbt(tag);
        chunk.markPosForPostprocessing(pos);
        if (!chunk.getBlockEntitiesPos().contains(pos)) throw new IllegalStateException("Missing W1 test NBT");
        //?}
    }

    private static boolean emptyForCount(net.minecraft.world.level.block.state.BlockState state) {
        //? if neoforge && <26.1 {
        /*return state.isEmpty();
        *///?} else {
        return state.isAir();
        //?}
    }

    /** The section packet begins with vanilla's nonEmptyBlockCount. Test only. */
    public static int checkCounts(net.minecraft.world.level.chunk.LevelChunkSection section, int previousFluids) {
        //? if <26.1 {
        int blocks = 0, fluids = 0;
        for (int i = 0; i < 4096; i++) {
            var state = section.getBlockState(i & 15, i >>> 8, (i >>> 4) & 15);
            if (!emptyForCount(state)) blocks++;
            if (!state.getFluidState().isEmpty()) fluids++;
        }
        // recalcBlockCounts adds fluids separately. Incremental setBlockState only
        // adjusts nonEmptyBlockCount for blocks, even when a fluid moves.
        int expected = blocks + (previousFluids < 0 ? fluids : previousFluids);
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            section.write(buffer);
            int actual = buffer.readShort();
            if (actual != expected || section.hasOnlyAir() != (blocks == 0 && fluids == 0))
                throw new IllegalStateException("Section count " + actual + " expected " + expected);
            return fluids;
        } finally {
            buffer.release();
        }
        //?} else {
        /*return 0;
        *///?}
    }

    public static boolean unloaded(ServerLevel level, ChunkPos pos) {
        //? if <26.1 {
        var map = level.getChunkSource().chunkMap;
        return map.getVisibleChunkIfPresent(pos.toLong()) == null
                && !((com.hbm_m.mixin.ChunkMapAccessor) map).hbm$pendingUnloads().containsKey(pos.toLong());
        //?} else {
        /*var map = level.getChunkSource().chunkMap;
        return map.getVisibleChunkIfPresent(pos.toLong()) == null && !map.pendingUnloads.containsKey(pos.toLong());
        *///?}
    }

    /** Diagnostic only. Observe an existing generation step without scheduling any work. */
    public static boolean stageReady(ChunkHolder holder, int stage) {
        //? if forge {
        var status = switch (stage) {
            case 0 -> net.minecraft.world.level.chunk.ChunkStatus.NOISE;
            case 1 -> net.minecraft.world.level.chunk.ChunkStatus.SURFACE;
            case 2 -> net.minecraft.world.level.chunk.ChunkStatus.CARVERS;
            default -> net.minecraft.world.level.chunk.ChunkStatus.FEATURES;
        };
        var result = holder.getFutureIfPresentUnchecked(status).getNow(null);
        return result != null && result.left().isPresent();
        //?} elif <26.1 {
        /*var status = switch (stage) {
            case 0 -> net.minecraft.world.level.chunk.status.ChunkStatus.NOISE;
            case 1 -> net.minecraft.world.level.chunk.status.ChunkStatus.SURFACE;
            case 2 -> net.minecraft.world.level.chunk.status.ChunkStatus.CARVERS;
            default -> net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES;
        };
        return holder.getChunkIfPresentUnchecked(status) != null;
        *///?} else {
        /*return holder.getChunkIfPresentUnchecked(stage < 3
                ? net.minecraft.world.level.chunk.status.ChunkStatus.TERRAIN
                : net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES) != null;
        *///?}
    }

    public static String stageTimes(long[] ms) {
        //? if <26.1 {
        return " meanReadyMs[noise,surface,carvers,features]=" + java.util.Arrays.toString(ms);
        //?} else {
        /*return " meanReadyMs[terrain,features]=" + ms[0] + "," + ms[3];
        *///?}
    }

    public static String ticketHistogram(ServerLevel level) {
        var map = level.getChunkSource().chunkMap;
        //? if <26.1 {
        var access = (com.hbm_m.mixin.ChunkMapAccessor) map;
        var holders = access.invokeGetChunks();
        int pending = access.hbm$pendingUnloads().size();
        //?} else {
        /*var holders = map.visibleChunkMap.values();
        int pending = map.pendingUnloads.size();
        *///?}
        int[] counts = new int[14];
        for (var holder : holders) counts[Math.max(0, Math.min(13, holder.getTicketLevel() - 33))]++;
        return "levels[<=33,34..45,>45]=" + java.util.Arrays.toString(counts) + " pendingUnloads=" + pending;
    }

    public static boolean featuresComplete(ChunkHolder holder, ChunkAccess expected) {
        //? if forge {
        var result = holder.getFutureIfPresentUnchecked(net.minecraft.world.level.chunk.ChunkStatus.FEATURES).getNow(null);
        var chunk = result == null ? null : result.left().orElse(null);
        return chunk != null && (expected == null || chunk == expected);
        //?} else {
        /*var chunk = holder.getChunkIfPresentUnchecked(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES);
        return chunk != null && (expected == null || chunk == expected);
        *///?}
    }

    public static boolean advanced(ChunkHolder holder) {
        //? if forge {
        for (var status : net.minecraft.world.level.chunk.ChunkStatus.getStatusList()) {
            if (!status.isOrAfter(net.minecraft.world.level.chunk.ChunkStatus.INITIALIZE_LIGHT)) continue;
            var future = holder.getFutureIfPresentUnchecked(status);
            // Ticket demotion fills unused slots with distinct completed UNLOADED results.
            if (future == ChunkHolder.UNLOADED_CHUNK_FUTURE) continue;
            if (!future.isDone() || future.isCompletedExceptionally()) return true;
            var result = future.getNow(null);
            if (result == null || result.left().isPresent()) return true;
        }
        return false;
        //?} else {
        /*for (var entry : holder.getAllFutures()) {
            if (entry.getFirst().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.INITIALIZE_LIGHT)
                    && entry.getSecond() != null) return true;
        }
        return false;
        *///?}
    }

    public static LevelChunk ticking(ChunkHolder holder) {
        if (holder == null || holder.getTicketLevel() > ChunkLevel.byStatus(net.minecraft.server.level.FullChunkStatus.BLOCK_TICKING))
            return null;
        //? if forge {
        var result = holder.getTickingChunkFuture().getNow(null);
        return result == null ? null : result.left().orElse(null);
        //?} else {
        /*var result = holder.getTickingChunkFuture().getNow(null);
        return result == null ? null : result.orElse(null);
        *///?}
    }

    /** Test only. Wait for region IO before checking the saved status. */
    public static void verifyDisk(ServerLevel level, ChunkPos[] centers) {
        //? if <26.1 {
        var map = level.getChunkSource().chunkMap;
        map.flushWorker();
        for (ChunkPos pos : centers) {
            var tag = map.read(pos).join().orElseThrow(() -> new IllegalStateException("Missing disk chunk " + pos));
            if (!"minecraft:features".equals(tag.getString("Status"))
                    || tag.getInt("xPos") != pos.x || tag.getInt("zPos") != pos.z)
                throw new IllegalStateException("Unexpected disk chunk " + pos + " status=" + tag.getString("Status"));
        }
        //?}
    }

    public static int featureLevel() {
        //? if forge {
        return ChunkLevel.byStatus(net.minecraft.world.level.chunk.ChunkStatus.FEATURES);
        //?} else {
        /*return ChunkLevel.byStatus(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES);
        *///?}
    }

    public static CompletableFuture<ChunkAccess> features(ServerLevel level, ChunkHolder holder) {
        var map = level.getChunkSource().chunkMap;
        //? if forge {
        return holder.getOrScheduleFuture(net.minecraft.world.level.chunk.ChunkStatus.FEATURES, map)
                .thenApply(result -> result.left().orElseThrow(() ->
                        new IllegalStateException("FEATURES: " + result.right().orElse(null))));
        //?} else {
        /*var future = holder.scheduleChunkGenerationTask(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES, map);
        return future.thenApply(result -> {
            var chunk = result.orElse(null);
            if (chunk == null) throw new IllegalStateException("FEATURES: " + result.getError());
            return chunk;
        });
        *///?}
    }

    public static boolean atFeatures(ChunkAccess chunk) {
        //? if forge {
        return chunk.getStatus() == net.minecraft.world.level.chunk.ChunkStatus.FEATURES;
        //?} else {
        /*return chunk.getPersistedStatus() == net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES;
        *///?}
    }
}

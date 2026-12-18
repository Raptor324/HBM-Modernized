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
        /*return false;
        *///?}
    }

    public static boolean featuresComplete(ChunkHolder holder, ChunkAccess expected) {
        //? if forge {
        var result = holder.getFutureIfPresentUnchecked(net.minecraft.world.level.chunk.ChunkStatus.FEATURES).getNow(null);
        var chunk = result == null ? null : result.left().orElse(null);
        return chunk != null && (expected == null || chunk == expected);
        //?} elif <26.1 {
        /*var chunk = holder.getChunkIfPresentUnchecked(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES);
        return chunk != null && (expected == null || chunk == expected);
        *///?} else {
        /*return false;
        *///?}
    }

    public static boolean advanced(ChunkHolder holder) {
        //? if forge {
        for (var status : net.minecraft.world.level.chunk.ChunkStatus.getStatusList()) {
            if (status.isOrAfter(net.minecraft.world.level.chunk.ChunkStatus.INITIALIZE_LIGHT)
                    && holder.getFutureIfPresentUnchecked(status) != ChunkHolder.UNLOADED_CHUNK_FUTURE) return true;
        }
        return false;
        //?} elif <26.1 {
        /*if (holder.getGenerationRefCount() != 0) return true;
        for (var entry : holder.getAllFutures()) {
            if (entry.getFirst().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.INITIALIZE_LIGHT)
                    && entry.getSecond() != null) return true;
        }
        return false;
        *///?} else {
        /*return true;
        *///?}
    }

    public static LevelChunk ticking(ChunkHolder holder) {
        if (holder == null || holder.getTicketLevel() > ChunkLevel.byStatus(net.minecraft.server.level.FullChunkStatus.BLOCK_TICKING))
            return null;
        //? if forge {
        var result = holder.getTickingChunkFuture().getNow(null);
        return result == null ? null : result.left().orElse(null);
        //?} elif <26.1 {
        /*var result = holder.getTickingChunkFuture().getNow(null);
        return result == null ? null : result.orElse(null);
        *///?} else {
        /*return null;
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
        //?} elif <26.1 {
        /*return ChunkLevel.byStatus(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES);
        *///?} else {
        /*throw new UnsupportedOperationException("W1 probe requires Minecraft 1.20.1 or 1.21.1");
        *///?}
    }

    public static CompletableFuture<ChunkAccess> features(ServerLevel level, ChunkHolder holder) {
        var map = level.getChunkSource().chunkMap;
        //? if forge {
        return holder.getOrScheduleFuture(net.minecraft.world.level.chunk.ChunkStatus.FEATURES, map)
                .thenApply(result -> result.left().orElseThrow(() ->
                        new IllegalStateException("FEATURES: " + result.right().orElse(null))));
        //?} elif <26.1 {
        /*var future = holder.scheduleChunkGenerationTask(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES, map);
        map.runGenerationTasks();
        return future.thenApply(result -> {
            var chunk = result.orElse(null);
            if (chunk == null) throw new IllegalStateException("FEATURES: " + result.getError());
            return chunk;
        });
        *///?} else {
        /*throw new UnsupportedOperationException();
        *///?}
    }

    public static boolean atFeatures(ChunkAccess chunk) {
        //? if forge {
        return chunk.getStatus() == net.minecraft.world.level.chunk.ChunkStatus.FEATURES;
        //?} elif <26.1 {
        /*return chunk.getPersistedStatus() == net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES;
        *///?} else {
        /*return false;
        *///?}
    }
}

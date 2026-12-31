package com.hbm_m.explosion;

import com.hbm_m.platform.BlastGenerationHooks;
import com.hbm_m.platform.LevelHooks;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Server-thread only. Indices use the same x/z/y bit order as LevelChunkSection, relative to minY. */
public final class W1ProtoCarver {
    private W1ProtoCarver() {}

    enum Rejection { No3x3, Live, NotProto, Status, Light, NeighborLvl, NeighborFeat, Advanced }

    public static boolean exclusive(ServerLevel level, ProtoChunk chunk) {
        return rejection(level, chunk) == null;
    }

    static Rejection rejection(ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess access) {
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Off-thread W1 edit");
        if (!(access instanceof ProtoChunk chunk) || chunk instanceof ImposterProtoChunk) return Rejection.NotProto;
        if (!BlastGenerationHooks.atFeatures(chunk)) return Rejection.Status;
        if (chunk.isLightCorrect()) return Rejection.Light;
        int features = BlastGenerationHooks.featureLevel();
        long key = chunk.getPos().toLong();
        var map = level.getChunkSource().chunkMap;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long neighbor = ChunkPos.asLong(ChunkPos.getX(key) + dx, ChunkPos.getZ(key) + dz);
            var holder = map.getVisibleChunkIfPresent(neighbor);
            if (holder == null || holder.getTicketLevel() != features) return Rejection.NeighborLvl;
            if (!BlastGenerationHooks.featuresComplete(holder, neighbor == key ? chunk : null)) return Rejection.NeighborFeat;
            if (neighbor == key && BlastGenerationHooks.advanced(holder)) return Rejection.Advanced;
        }
        return null;
    }

    public static int index(int x, int relativeY, int z) {
        return (relativeY << 8) | ((z & 15) << 4) | (x & 15);
    }

    /** False means the caller must defer or use FULL. No edits before the ownership check. */
    public static boolean carve(ServerLevel level, ProtoChunk chunk, BitSet mask, Int2ObjectMap<BlockState> replacements) {
        if (!exclusive(level, chunk)) return false;
        var sections = chunk.getSections();
        if (mask.length() > sections.length * 4096) throw new IllegalArgumentException("Mask exceeds chunk");
        for (var entry : replacements.int2ObjectEntrySet()) {
            if (!mask.get(entry.getIntKey()) || entry.getValue() == null || entry.getValue().hasBlockEntity())
                throw new IllegalArgumentException("Invalid W1 replacement");
        }
        if (mask.isEmpty()) return true;
        int minY = LevelHooks.minY(level);
        BlastGenerationHooks.removeCarvedEntities(chunk, minY, mask);
        for (BlockPos pos : new ArrayList<>(chunk.getBlockEntitiesPos())) {
            if (mask.get(index(pos.getX(), pos.getY() - minY, pos.getZ()))) chunk.removeBlockEntity(pos);
        }
        var post = chunk.getPostProcessing();
        for (int s = 0; s < sections.length; s++) {
            int start = s << 12;
            int bit = mask.nextSetBit(start);
            if (bit < 0) break;
            if (bit >= start + 4096) continue;
            var section = sections[s];
            for (; bit >= 0 && bit < start + 4096; bit = mask.nextSetBit(bit + 1)) {
                section.setBlockState(bit & 15, (bit >>> 8) & 15, (bit >>> 4) & 15,
                        replacements.getOrDefault(bit, Blocks.AIR.defaultBlockState()), false);
            }
            section.recalcBlockCounts();
            var list = post == null ? null : post[s];
            if (list == null) continue;
            // ProtoChunk stores x/y/z, unlike the section's x/z/y.
            int keep = 0;
            for (int i = 0; i < list.size(); i++) {
                short packed = list.getShort(i);
                int local = index(packed, (packed >>> 4) & 15, packed >>> 8);
                if (!mask.get(start + local)) list.set(keep++, packed);
            }
            list.size(keep);
        }
        var types = EnumSet.noneOf(Heightmap.Types.class);
        for (var entry : chunk.getHeightmaps()) {
            types.add(entry.getKey());
            // primeHeightmaps leaves columns with no matching block untouched.
            Arrays.fill(entry.getValue().getRawData(), 0L);
        }
        Heightmap.primeHeightmaps(chunk, types);
        chunk.setUnsaved(true);
        return true;
    }
}

package com.hbm_m.world.lod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.network.lod.MachineLodDeltaPacket;
import it.unimi.dsi.fastutil.ints.Int2LongMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Per-dimension server index of placed multiblock machines, partitioned into 256x256 regions
 * (8 bytes per machine + block-ID string palette).
 *
 * <p>Allows clients running Distant Horizons or Voxy to render distant factories immediately
 * on join without physically visiting those chunks first.</p>
 */
public final class MachineLodSavedData extends SavedData {

    private static final String DATA_NAME = "hbm_m_machine_lod";
    /** v2 fixes legacy skyLight=0 entries sampled inside solid UniversalMachinePartBlock at pos.above(). */
    private static final int FORMAT_VERSION = 2;

    public record RegionSnapshot(int version, String[] palette, long[] entries) {}

    private static final class RegionBucket {
        int version = 1;
        final List<String> palette = new ArrayList<>();
        final Map<String, Integer> paletteLookup = new HashMap<>();
        /** localPosKey -> packed 64-bit entry */
        final Int2LongOpenHashMap entries = new Int2LongOpenHashMap();

        int getOrAddPalette(String blockId) {
            Integer existing = paletteLookup.get(blockId);
            if (existing != null) return existing;
            int idx = palette.size();
            palette.add(blockId);
            paletteLookup.put(blockId, idx);
            return idx;
        }
    }

    private final Long2ObjectOpenHashMap<RegionBucket> regions = new Long2ObjectOpenHashMap<>();

    public MachineLodSavedData() {}

    public static MachineLodSavedData get(ServerLevel level) {
        return com.hbm_m.platform.LevelHooks.getOrCreateSavedData(
                level, DATA_NAME, MachineLodSavedData::load, MachineLodSavedData::new);
    }

    public static void recordPlaced(ServerLevel level, BlockPos pos, BlockState state, Direction facing) {
        if (level == null || pos == null || state == null) return;
        String stateSpec = MachineLodStateCodec.encode(state);
        if (stateSpec.isEmpty()) return;
        Direction dir = facing;
        if (dir == null && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            dir = state.getValue(HorizontalDirectionalBlock.FACING);
        }
        if (dir == null) dir = Direction.NORTH;

        int skyLight = MachineLodPacking.sampleAmbientSkyLight(level, pos, state);

        MachineLodSavedData data = get(level);
        long rKey = MachineLodPacking.regionKey(pos.getX(), pos.getZ());
        int newVersion;
        synchronized (data) {
            RegionBucket bucket = data.regions.get(rKey);
            if (bucket == null) {
                bucket = new RegionBucket();
                data.regions.put(rKey, bucket);
            }
            int palIdx = bucket.getOrAddPalette(stateSpec);
            long packed = MachineLodPacking.pack(pos.getX(), pos.getY(), pos.getZ(), palIdx, dir, skyLight);
            int localKey = MachineLodPacking.localPosKey(pos);
            boolean existed = bucket.entries.containsKey(localKey);
            long prev = bucket.entries.put(localKey, packed);
            if (existed && prev == packed) {
                return;
            }
            bucket.version++;
            newVersion = bucket.version;
            data.setDirty();
        }
        MachineLodDeltaPacket.broadcastToDimension(level, rKey, newVersion, pos, stateSpec, dir, skyLight, true);
    }

    /**
     * Fast scan of a loaded chunk's block entities so pre-existing multiblocks in older
     * worlds are automatically indexed into {@link MachineLodSavedData} without needing
     * to break and re-place them.
     */
    public static void scanLoadedChunk(ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (level == null || chunk == null) return;
        var bes = chunk.getBlockEntities();
        if (bes.isEmpty()) return;
        for (net.minecraft.world.level.block.entity.BlockEntity be : bes.values()) {
            if (be == null) continue;
            BlockState state = be.getBlockState();
            if (state != null && state.getBlock() instanceof com.hbm_m.interfaces.IMultiblockController) {
                recordPlaced(level, be.getBlockPos(), state, null);
            }
        }
    }

    public static void recordRemoved(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return;
        MachineLodSavedData data = get(level);
        long rKey = MachineLodPacking.regionKey(pos.getX(), pos.getZ());
        int localKey = MachineLodPacking.localPosKey(pos);
        int newVersion;
        synchronized (data) {
            RegionBucket bucket = data.regions.get(rKey);
            if (bucket == null || !bucket.entries.containsKey(localKey)) return;
            bucket.entries.remove(localKey);
            bucket.version++;
            newVersion = bucket.version;
            if (bucket.entries.isEmpty()) {
                bucket.palette.clear();
                bucket.paletteLookup.clear();
            }
            data.setDirty();
        }
        MachineLodDeltaPacket.broadcastToDimension(level, rKey, newVersion, pos, "", Direction.NORTH, 15, false);
    }

    @Nullable
    public synchronized RegionSnapshot getRegionSnapshotIfChanged(long regionKey, int clientCachedVersion) {
        RegionBucket bucket = regions.get(regionKey);
        if (bucket == null) {
            // If client had something cached (version > 0) and region is now empty, tell it to clear.
            if (clientCachedVersion > 0) {
                return new RegionSnapshot(0, new String[0], new long[0]);
            }
            return null;
        }
        if (bucket.version == clientCachedVersion) {
            return null;
        }
        String[] pal = bucket.palette.toArray(new String[0]);
        long[] ents = new long[bucket.entries.size()];
        int i = 0;
        for (Int2LongMap.Entry e : bucket.entries.int2LongEntrySet()) {
            ents[i++] = e.getLongValue();
        }
        return new RegionSnapshot(bucket.version, pal, ents);
    }

    private static MachineLodSavedData load(CompoundTag nbt) {
        MachineLodSavedData data = new MachineLodSavedData();
        boolean upgradeLegacySky = nbt.getInt("fmtVer") < FORMAT_VERSION;
        boolean upgradedAny = false;
        ListTag regionList = nbt.getList("regions", Tag.TAG_COMPOUND);
        for (int i = 0; i < regionList.size(); i++) {
            CompoundTag rt = regionList.getCompound(i);
            long rKey = rt.getLong("key");
            RegionBucket bucket = new RegionBucket();
            bucket.version = Math.max(1, rt.getInt("ver"));
            ListTag palTag = rt.getList("pal", Tag.TAG_STRING);
            for (int p = 0; p < palTag.size(); p++) {
                bucket.getOrAddPalette(palTag.getString(p));
            }
            long[] arr = rt.getLongArray("entries");
            for (long packed : arr) {
                if (upgradeLegacySky && MachineLodPacking.unpackSkyLight(packed) == 0) {
                    packed = MachineLodPacking.withSkyLight(packed, 15);
                    upgradedAny = true;
                }
                int localKey = MachineLodPacking.unpackLocalPosKey(packed);
                bucket.entries.put(localKey, packed);
            }
            if (!bucket.entries.isEmpty()) {
                data.regions.put(rKey, bucket);
            }
        }
        if (upgradedAny) {
            data.setDirty();
        }
        return data;
    }

    //? if < 1.21.1 {
    @Override
    public synchronized CompoundTag save(CompoundTag nbt) {
    //?} else {
    /*@Override
    public synchronized CompoundTag save(CompoundTag nbt, net.minecraft.core.HolderLookup.Provider provider) {
    *///?}
        ListTag regionList = new ListTag();
        for (Long2ObjectMap.Entry<RegionBucket> e : regions.long2ObjectEntrySet()) {
            RegionBucket bucket = e.getValue();
            if (bucket.entries.isEmpty()) continue;
            CompoundTag rt = new CompoundTag();
            rt.putLong("key", e.getLongKey());
            rt.putInt("ver", bucket.version);
            ListTag palTag = new ListTag();
            for (String id : bucket.palette) {
                palTag.add(StringTag.valueOf(id));
            }
            rt.put("pal", palTag);
            long[] arr = new long[bucket.entries.size()];
            int idx = 0;
            for (Int2LongMap.Entry entry : bucket.entries.int2LongEntrySet()) {
                arr[idx++] = entry.getLongValue();
            }
            rt.putLongArray("entries", arr);
            regionList.add(rt);
        }
        nbt.putInt("fmtVer", FORMAT_VERSION);
        nbt.put("regions", regionList);
        return nbt;
    }
}

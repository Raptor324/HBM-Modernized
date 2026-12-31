package com.hbm_m.handler.pollution;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 1:1 port of {@code PollutionHandler.PollutionPerWorld} (1.7.10).
 *
 * <p>The original writes a separate file {@code hbmpollution.dat} and hooks into
 * {@code WorldEvent.Load/Save}. Here the world's {@link SavedData} handles it - the same
 * storage that {@code AnnihilatorPoolManager} and {@code SatelliteManager} also use in the port.
 * The NBT format inside the {@code entries} list is unchanged.</p>
 */
public class PollutionSavedData extends SavedData {

    private static final String DATA_NAME = "hbm_modernized_pollution";

    /**
     * Key is <b>not</b> a chunk position, but a grid cell of 64x64 blocks
     * ({@code x >> 6}) - just like in the original, which also repurposes
     * {@code ChunkCoordIntPair} for this.
     */
    public final Map<ChunkPos, PollutionData> pollution = new HashMap<>();

    public static PollutionSavedData get(ServerLevel level) {
        return com.hbm_m.platform.LevelHooks.getOrCreateSavedData(level, DATA_NAME,
                PollutionSavedData::load, PollutionSavedData::new);
    }

    private static PollutionSavedData load(CompoundTag nbt) {
        PollutionSavedData data = new PollutionSavedData();
        ListTag list = nbt.getList("entries", Tag.TAG_COMPOUND);

        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            data.pollution.put(
                    new ChunkPos(entry.getInt("chunkX"), entry.getInt("chunkZ")),
                    PollutionData.fromNBT(entry));
        }
        return data;
    }

    //? if < 1.21.1 {
    @Override
    public CompoundTag save(CompoundTag nbt) {
    //?} else {
    /*@Override
    public CompoundTag save(CompoundTag nbt, net.minecraft.core.HolderLookup.Provider provider) {
    *///?}
        ListTag list = new ListTag();

        for (Map.Entry<ChunkPos, PollutionData> entry : pollution.entrySet()) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("chunkX", entry.getKey().x);
            tag.putInt("chunkZ", entry.getKey().z);
            entry.getValue().toNBT(tag);
            list.add(tag);
        }

        nbt.put("entries", list);
        return nbt;
    }
}

package com.hbm_m.worldimport.engine;

import com.hbm_m.lib.RefStrings;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
//? if >= 1.21.1 {
/*import net.minecraft.nbt.NbtAccounter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
*///?}

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;

/**
 * Cross-version compatibility facade for offline world-import I/O, DataVersion checks,
 * and chunk-level radiation NBT serialization across 1.20.1, 1.21.1, and 26.3.
 */
public final class ImportIoCompat {

    private ImportIoCompat() {}

    public static RegionFile openRegionFile(Path file, Path directory, RegionFileVersion version, boolean sync) throws IOException {
        //? if < 1.21.1 {
        return new RegionFile(file, directory, version, sync);
        //?} else {
        /*RegionStorageInfo info = new RegionStorageInfo(RefStrings.MODID + "_worldimport", Level.OVERWORLD, "chunk");
        return new RegionFile(info, file, directory, version, sync);
        *///?}
    }

    public static CompoundTag readCompressed(Path file) throws IOException {
        //? if < 1.21.1 {
        return NbtIo.readCompressed(file.toFile());
        //?} else {
        /*return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        *///?}
    }

    public static CompoundTag readCompressed(InputStream in) throws IOException {
        //? if < 1.21.1 {
        return NbtIo.readCompressed(in);
        //?} else {
        /*return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        *///?}
    }

    public static void writeCompressed(CompoundTag tag, Path file) throws IOException {
        //? if < 1.21.1 {
        NbtIo.writeCompressed(tag, file.toFile());
        //?} else {
        /*NbtIo.writeCompressed(tag, file);
        *///?}
    }

    public static void writeCompressed(CompoundTag tag, OutputStream out) throws IOException {
        NbtIo.writeCompressed(tag, out);
    }

    public static int currentDataVersion() {
        //? if < 26.1 {
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        //?} else {
        /*return SharedConstants.getCurrentVersion().dataVersion().version();
        *///?}
    }

    public static String currentMcVersionName() {
        //? if < 26.1 {
        return SharedConstants.getCurrentVersion().getName();
        //?} else {
        /*return SharedConstants.getCurrentVersion().name();
        *///?}
    }

    /**
     * Maps a Minecraft DataVersion to its major release branch for the same-MC-version import gate.
     */
    public static String mcBranchForDataVersion(int dataVersion) {
        if (dataVersion == currentDataVersion()) {
            return mcBranchForName(currentMcVersionName());
        }
        if (dataVersion >= 3463 && dataVersion <= 3465) return "1.20.1";
        if (dataVersion >= 3953 && dataVersion <= 3955) return "1.21.1";
        if (dataVersion >= 4600) return mcBranchForName(currentMcVersionName());
        return "unknown(" + dataVersion + ")";
    }

    private static String mcBranchForName(String name) {
        if (name == null || name.isEmpty()) return "unknown";
        if (name.startsWith("1.20.1")) return "1.20.1";
        if (name.startsWith("1.21.1")) return "1.21.1";
        if (name.startsWith("26.3")) return "26.3";
        return name;
    }

    public static boolean isModLoaded(String modId) {
        return dev.architectury.platform.Platform.isModLoaded(modId);
    }

    public static long asLong(net.minecraft.nbt.NumericTag tag) {
        //? if < 26.1 {
        return tag.getAsLong();
        //?} else {
        /*return tag.longValue();
        *///?}
    }

    public static int asInt(net.minecraft.nbt.NumericTag tag) {
        //? if < 26.1 {
        return tag.getAsInt();
        //?} else {
        /*return tag.intValue();
        *///?}
    }

    public static double asDouble(net.minecraft.nbt.NumericTag tag) {
        //? if < 26.1 {
        return tag.getAsDouble();
        //?} else {
        /*return tag.doubleValue();
        *///?}
    }

    public static String asString(net.minecraft.nbt.Tag tag) {
        //? if < 26.1 {
        return tag.getAsString();
        //?} else {
        /*return tag.asString().orElse(tag.toString());
        *///?}
    }

    public static int getInt(CompoundTag tag, String key) {
        //? if < 26.1 {
        return tag.getInt(key);
        //?} else {
        /*return tag.getIntOr(key, 0);
        *///?}
    }

    public static double getDouble(net.minecraft.nbt.ListTag list, int index) {
        //? if < 26.1 {
        return list.getDouble(index);
        //?} else {
        /*return list.getDoubleOr(index, 0.0);
        *///?}
    }

    /**
     * Writes converted ambient chunk radiation directly into the chunk NBT tag in the format
     * expected by the running loader/version.
     */
    public static void writeChunkRadiationTag(CompoundTag chunk, float ambientRad) {
        if (!Float.isFinite(ambientRad) || ambientRad <= 0.0f) return;
        CompoundTag payload = new CompoundTag();
        payload.putFloat("ambientRadiation", ambientRad);
        //? if < 1.21.1 {
        CompoundTag caps = chunk.getCompound("ForgeCaps");
        caps.put("hbm_m:chunk_radiation", payload);
        chunk.put("ForgeCaps", caps);
        //?} else {
        /*CompoundTag attachments = chunk.getCompound("neoforge:attachments");
        attachments.put("hbm_m:chunk_radiation", payload);
        chunk.put("neoforge:attachments", attachments);
        *///?}
    }
}

package com.hbm_m.network.lod;

import com.hbm_m.client.render.lod.MachineLodClientRegistry;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.network.S2CPacket;
import dev.architectury.networking.NetworkManager.PacketContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * S2C full snapshot of one 256x256 machine-LOD region (8 bytes per machine + string palette).
 */
public final class MachineLodRegionSyncPacket implements S2CPacket {

    public final ResourceLocation dimension;
    public final long regionKey;
    public final int version;
    public final String[] palette;
    public final long[] entries;

    public MachineLodRegionSyncPacket(ResourceLocation dimension, long regionKey, int version,
                                      String[] palette, long[] entries) {
        this.dimension = dimension;
        this.regionKey = regionKey;
        this.version = version;
        this.palette = palette;
        this.entries = entries;
    }

    public static MachineLodRegionSyncPacket decode(FriendlyByteBuf buf) {
        ResourceLocation dim = buf.readResourceLocation();
        long rKey = buf.readLong();
        int ver = buf.readVarInt();
        int palLen = Math.min(buf.readVarInt(), 4096);
        String[] pal = new String[palLen];
        for (int i = 0; i < palLen; i++) {
            pal[i] = buf.readUtf(512);
        }
        int entryLen = Math.min(buf.readVarInt(), 65536);
        long[] ents = new long[entryLen];
        for (int i = 0; i < entryLen; i++) {
            ents[i] = buf.readLong();
        }
        return new MachineLodRegionSyncPacket(dim, rKey, ver, pal, ents);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        buf.writeLong(regionKey);
        buf.writeVarInt(version);
        buf.writeVarInt(palette.length);
        for (String id : palette) {
            buf.writeUtf(id, 512);
        }
        buf.writeVarInt(entries.length);
        for (long e : entries) {
            buf.writeLong(e);
        }
    }

    public static void handle(MachineLodRegionSyncPacket msg, PacketContext context) {
        context.queue(() -> MachineLodClientRegistry.onRegionSync(
                msg.dimension, msg.regionKey, msg.version, msg.palette, msg.entries));
    }

    public static void sendTo(ServerPlayer player, ResourceLocation dimension, long regionKey,
                              int version, String[] palette, long[] entries) {
        ModPacketHandler.sendToPlayer(player, ModPacketHandler.MACHINE_LOD_REGION_SYNC,
                new MachineLodRegionSyncPacket(dimension, regionKey, version, palette, entries));
    }
}

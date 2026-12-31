package com.hbm_m.network.lod;

import com.hbm_m.network.C2SPacket;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.world.lod.MachineLodSavedData;
import dev.architectury.networking.NetworkManager.PacketContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * C2S request from a client with a LOD provider (DH/Voxy) asking the server
 * for any 256x256 machine-LOD regions whose version differs from the client cache.
 */
public final class MachineLodRegionRequestPacket implements C2SPacket {

    private static final int MAX_REGIONS_PER_REQUEST = 64;

    public final ResourceLocation dimension;
    public final long[] regionKeys;
    public final int[] cachedVersions;

    public MachineLodRegionRequestPacket(ResourceLocation dimension, long[] regionKeys, int[] cachedVersions) {
        this.dimension = dimension;
        this.regionKeys = regionKeys;
        this.cachedVersions = cachedVersions;
    }

    public static MachineLodRegionRequestPacket decode(FriendlyByteBuf buf) {
        ResourceLocation dim = buf.readResourceLocation();
        int count = Math.min(buf.readVarInt(), MAX_REGIONS_PER_REQUEST);
        long[] keys = new long[count];
        int[] versions = new int[count];
        for (int i = 0; i < count; i++) {
            keys[i] = buf.readLong();
            versions[i] = buf.readVarInt();
        }
        return new MachineLodRegionRequestPacket(dim, keys, versions);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        int count = Math.min(regionKeys.length, MAX_REGIONS_PER_REQUEST);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            buf.writeLong(regionKeys[i]);
            buf.writeVarInt(cachedVersions[i]);
        }
    }

    public static void handle(MachineLodRegionRequestPacket msg, PacketContext context) {
        context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayer player)) return;
            if (!(player.level() instanceof ServerLevel level)) return;
            if (!level.dimension().location().equals(msg.dimension)) return;

            MachineLodSavedData data = MachineLodSavedData.get(level);
            for (int i = 0; i < msg.regionKeys.length; i++) {
                long rKey = msg.regionKeys[i];
                int clientVer = msg.cachedVersions[i];
                MachineLodSavedData.RegionSnapshot snap = data.getRegionSnapshotIfChanged(rKey, clientVer);
                if (snap != null) {
                    MachineLodRegionSyncPacket.sendTo(player, msg.dimension, rKey, snap.version(), snap.palette(), snap.entries());
                }
            }
        });
    }

    public static void sendToServer(ResourceLocation dimension, long[] regionKeys, int[] cachedVersions) {
        ModPacketHandler.sendToServer(
                ModPacketHandler.MACHINE_LOD_REGION_REQUEST,
                new MachineLodRegionRequestPacket(dimension, regionKeys, cachedVersions));
    }
}

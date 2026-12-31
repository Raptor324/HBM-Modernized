package com.hbm_m.network.lod;

import com.hbm_m.client.render.lod.MachineLodClientRegistry;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.network.S2CPacket;
import dev.architectury.networking.NetworkManager.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * S2C incremental add/remove update when a multiblock machine is placed or destroyed.
 */
public final class MachineLodDeltaPacket implements S2CPacket {

    public final ResourceLocation dimension;
    public final long regionKey;
    public final int newVersion;
    public final BlockPos pos;
    public final String blockId;
    public final byte facing2D;
    public final byte skyLight;
    public final boolean added;

    public MachineLodDeltaPacket(ResourceLocation dimension, long regionKey, int newVersion,
                                 BlockPos pos, String blockId, byte facing2D, byte skyLight, boolean added) {
        this.dimension = dimension;
        this.regionKey = regionKey;
        this.newVersion = newVersion;
        this.pos = pos;
        this.blockId = blockId != null ? blockId : "";
        this.facing2D = facing2D;
        this.skyLight = skyLight;
        this.added = added;
    }

    public static MachineLodDeltaPacket decode(FriendlyByteBuf buf) {
        ResourceLocation dim = buf.readResourceLocation();
        long rKey = buf.readLong();
        int ver = buf.readVarInt();
        BlockPos pos = buf.readBlockPos();
        boolean added = buf.readBoolean();
        String blockId = added ? buf.readUtf(512) : "";
        byte facing = added ? buf.readByte() : 0;
        byte light = added ? buf.readByte() : 15;
        return new MachineLodDeltaPacket(dim, rKey, ver, pos, blockId, facing, light, added);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        buf.writeLong(regionKey);
        buf.writeVarInt(newVersion);
        buf.writeBlockPos(pos);
        buf.writeBoolean(added);
        if (added) {
            buf.writeUtf(blockId, 512);
            buf.writeByte(facing2D);
            buf.writeByte(skyLight);
        }
    }

    public static void handle(MachineLodDeltaPacket msg, PacketContext context) {
        context.queue(() -> MachineLodClientRegistry.onDelta(
                msg.dimension, msg.regionKey, msg.newVersion, msg.pos, msg.blockId,
                Direction.from2DDataValue(msg.facing2D & 0x3), msg.skyLight & 0xF, msg.added));
    }

    public static void broadcastToDimension(ServerLevel level, long regionKey, int newVersion,
                                            BlockPos pos, String blockId, Direction facing, int skyLight, boolean added) {
        if (level == null || level.getServer() == null) return;
        ResourceLocation dim = level.dimension().location();
        byte dir = (byte) (facing != null ? facing.get2DDataValue() : 0);
        byte light = (byte) Math.max(0, Math.min(15, skyLight));
        MachineLodDeltaPacket packet = new MachineLodDeltaPacket(dim, regionKey, newVersion, pos, blockId, dir, light, added);
        for (ServerPlayer player : level.players()) {
            ModPacketHandler.sendToPlayer(player, ModPacketHandler.MACHINE_LOD_DELTA, packet);
        }
    }
}

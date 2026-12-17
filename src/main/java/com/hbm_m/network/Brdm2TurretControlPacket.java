package com.hbm_m.network;

import com.hbm_m.compat.sbw.SbwCompat;

import dev.architectury.networking.NetworkManager.PacketContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * C2S packet syncing whether the local BRDM-2 driver has turret aiming active
 * (holding RMB or in 3rd-person camera).
 */
public class Brdm2TurretControlPacket implements C2SPacket {

    private final int entityId;
    private final boolean active;

    public Brdm2TurretControlPacket(int entityId, boolean active) {
        this.entityId = entityId;
        this.active = active;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.entityId);
        buf.writeBoolean(this.active);
    }

    public static Brdm2TurretControlPacket decode(FriendlyByteBuf buf) {
        return new Brdm2TurretControlPacket(buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(Brdm2TurretControlPacket packet, PacketContext context) {
        context.queue(() -> {
            Player player = context.getPlayer();
            if (player != null && player.getVehicle() != null
                    && player.getVehicle().getId() == packet.entityId
                    && player.getVehicle().getFirstPassenger() == player) {
                SbwCompat.setBrdmTurretControlActive(player.getVehicle(), packet.active);
            }
        });
    }
}

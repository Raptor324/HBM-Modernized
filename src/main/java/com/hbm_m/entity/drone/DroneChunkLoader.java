package com.hbm_m.entity.drone;

import java.util.Comparator;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * Port of the chunk-loading behavior of {@code EntityDeliveryDrone} (1.7.10 original, using
 * the legacy {@code ForgeChunkManager.Ticket} API with linear lookahead loading along the
 * flight path). The modern Forge 1.20.1 chunk ticket API no longer supports arbitrary chunk polygons,
 * only a radius around a target chunk - hence simplified here: a radius ticket moving with the
 * drone (as already established for missiles in {@link com.hbm_m.entity.missile.MissileBaseEntity}),
 * instead of the original line-segment lookahead. Functionally equivalent (the area around the
 * drone stays loaded), just without the exact "N chunks ahead along flight direction" padding.
 */
public final class DroneChunkLoader {

    private static final TicketType<UUID> CHUNK_TICKET =
            TicketType.create("hbm_m_drone", Comparator.comparing(UUID::toString));
    private static final int CHUNK_TICKET_RADIUS = 2;

    private static final WeakHashMap<EntityDeliveryDrone, ChunkPos> LOADED = new WeakHashMap<>();

    private DroneChunkLoader() {}

    public static void tick(EntityDeliveryDrone drone) {
        if (!(drone.level() instanceof ServerLevel server)) return;

        ChunkPos newPos = new ChunkPos(drone.blockPosition());
        ChunkPos oldPos = LOADED.get(drone);
        if (newPos.equals(oldPos)) return;

        if (oldPos != null) {
            server.getChunkSource().removeRegionTicket(CHUNK_TICKET, oldPos, CHUNK_TICKET_RADIUS, drone.getUUID());
        }
        server.getChunkSource().addRegionTicket(CHUNK_TICKET, newPos, CHUNK_TICKET_RADIUS, drone.getUUID());
        LOADED.put(drone, newPos);
    }

    public static void release(EntityDeliveryDrone drone) {
        ChunkPos pos = LOADED.remove(drone);
        if (pos != null && drone.level() instanceof ServerLevel server) {
            server.getChunkSource().removeRegionTicket(CHUNK_TICKET, pos, CHUNK_TICKET_RADIUS, drone.getUUID());
        }
    }
}

package com.hbm_m.util;

import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * {@code TrackerUtil}: forced position synchronization. The original accesses the entity tracker via reflection;
 * in 1.20 a teleport packet to all watchers suffices (the client then interpolates just like in the original).
 */
public class TrackerUtil {

    /** Force-teleports the given entity using the tracker */
    public static void sendTeleport(Level world, Entity e) {
        if (world instanceof ServerLevel server) {
            server.getChunkSource().broadcast(e, new ClientboundTeleportEntityPacket(e));
        }
    }
}

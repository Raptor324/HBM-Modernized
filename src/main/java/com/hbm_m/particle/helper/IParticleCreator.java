package com.hbm_m.particle.helper;

import com.hbm_m.network.AuxParticlePacket;
import com.hbm_m.network.ModPacketHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Functional interface that creates a custom client particle from NBT data.
 * Server sends via {@link #sendPacket} or {@link #broadcastFar} (no per-effect
 * {@code *Creator} boilerplate class required — register a lambda in {@link ParticleCreators}).
 */
@FunctionalInterface
public interface IParticleCreator {

    void makeParticle(ClientLevel level, Player player, RandomSource rand, double x, double y, double z, CompoundTag tag);

    static void sendPacket(ServerLevel level, double x, double y, double z, int range, CompoundTag data) {
        ModPacketHandler.sendToPlayersNear(level, x, y, z, range, ModPacketHandler.AUX_PARTICLE,
            new AuxParticlePacket(data, x, y, z));
    }

    /**
     * Broadcasts a long-range particle packet across the entire dimension (or 1000 blocks
     * when {@code enableMissileNetworkTrack} is disabled), suitable for DH/Voxy-visible effects.
     */
    static void broadcastFar(Level level, String type, double x, double y, double z, CompoundTag data) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        data.putString("type", type);
        int range = com.hbm_m.config.ModClothConfig.get().enableMissileNetworkTrack
                ? Integer.MAX_VALUE : 1000;
        sendPacket(serverLevel, x, y, z, range, data);
    }
}

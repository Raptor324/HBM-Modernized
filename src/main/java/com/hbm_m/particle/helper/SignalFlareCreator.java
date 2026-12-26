package com.hbm_m.particle.helper;

import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.particle.nt.SignalFlareNT;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Dimension-wide broadcast creator for long-range signal flares ({@code g26_flare*}).
 * Follows the same {@link AuxParticlePacket} broadcast pattern as {@link NukeTorexCreator}
 * so flares remain visible across kilometers regardless of vanilla entity tracking distance.
 */
public class SignalFlareCreator implements IParticleCreator {

    private static final String TYPE = "signal_flare";

    public static void broadcastLaunch(Level level, int flareId,
                                       double x, double y, double z,
                                       double mx, double my, double mz,
                                       float velocity, double gravity,
                                       int lifetime, int colorType) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        CompoundTag tag = new CompoundTag();
        tag.putString("type", TYPE);
        tag.putString("action", "spawn");
        tag.putInt("id", flareId);
        tag.putDouble("mx", mx);
        tag.putDouble("my", my);
        tag.putDouble("mz", mz);
        tag.putFloat("vel", velocity);
        tag.putDouble("grav", gravity);
        tag.putInt("life", lifetime);
        tag.putInt("color", colorType);
        int range = com.hbm_m.config.ModClothConfig.get().enableMissileNetworkTrack
                ? Integer.MAX_VALUE : 1000;
        IParticleCreator.sendPacket(serverLevel, x, y, z, range, tag);
    }

    public static void broadcastImpact(Level level, int flareId, double x, double y, double z, boolean entityHit) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        CompoundTag tag = new CompoundTag();
        tag.putString("type", TYPE);
        tag.putString("action", "impact");
        tag.putInt("id", flareId);
        tag.putBoolean("entityHit", entityHit);
        int range = com.hbm_m.config.ModClothConfig.get().enableMissileNetworkTrack
                ? Integer.MAX_VALUE : 1000;
        IParticleCreator.sendPacket(serverLevel, x, y, z, range, tag);
    }

    @Override
    public void makeParticle(ClientLevel level, Player player, RandomSource rand,
                             double x, double y, double z, CompoundTag tag) {
        String action = tag.getString("action");
        int flareId = tag.getInt("id");
        if ("impact".equals(action)) {
            SignalFlareNT.onImpact(flareId, x, y, z, tag.getBoolean("entityHit"));
            return;
        }
        double mx = tag.getDouble("mx");
        double my = tag.getDouble("my");
        double mz = tag.getDouble("mz");
        float vel = tag.getFloat("vel");
        double grav = tag.getDouble("grav");
        int life = tag.getInt("life");
        int color = tag.getInt("color");
        SignalFlareNT flare = new SignalFlareNT(level, flareId, x, y, z, mx, my, mz, vel, grav, life, color);
        ParticleEngineNT.INSTANCE.add(flare);
    }
}

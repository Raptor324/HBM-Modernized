package com.hbm_m.client.particle;

import com.hbm_m.client.missile.track.MissileTrackClient;
import com.hbm_m.client.render.shader.NukeLightTracker;
import com.hbm_m.client.sound.MissileSoundEngine;
import com.hbm_m.compat.flashback.ReplayTimeline;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.powerarmor.ModEventHandlerClient;
import net.minecraft.client.Minecraft;

/** Client-thread boundary between Flashback snapshots, including paused seeks without a game tick. */
public final class ReplayEffects {
    private static ReplayTimeline snapshot;

    private ReplayEffects() {}

    public static ReplayTimeline sync() {
        Object server = Minecraft.getInstance().getSingleplayerServer();
        ReplayTimeline next = server instanceof ReplayTimeline.Source source ? source.hbm_m$timeline() : null;
        if (next != snapshot) {
            snapshot = next;
            MissileTrackClient.clear();
            MissileSoundEngine.clear();
            ParticleEngineNT.INSTANCE.clearReplayEffects();
            NukeLightTracker.reset();
            ModEventHandlerClient.flashTimestamp = 0;
            ModEventHandlerClient.shakeTimestamp = 0;
        }
        return next;
    }

    public static int tick() {
        Object server = Minecraft.getInstance().getSingleplayerServer();
        return server instanceof ReplayTimeline.Source source ? source.getReplayTick() : -1;
    }

}

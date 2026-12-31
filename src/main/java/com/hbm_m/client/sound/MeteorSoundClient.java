package com.hbm_m.client.sound;

import java.util.Map;
import java.util.WeakHashMap;

import com.hbm_m.entity.projectile.EntityMeteor;
import com.hbm_m.sound.HbmSoundsNT;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/**
 * Client part of {@code EntityMeteor}: the looping sound {@code hbm:entity.meteoriteFallingLoop} (volume 1,
 * pitch 0.9-1.1) starts as soon as the player is closer than 210 blocks and follows the meteor.
 */
public final class MeteorSoundClient {

    private static final Map<EntityMeteor, FallingSound> SOUNDS = new WeakHashMap<>();

    private MeteorSoundClient() { }

    public static void tick(EntityMeteor meteor) {
        FallingSound sound = SOUNDS.get(meteor);

        if (sound == null) {
            sound = new FallingSound(meteor, 0.9F + meteor.level().random.nextFloat() * 0.2F);
            SOUNDS.put(meteor, sound);
        }

        if (!Minecraft.getInstance().getSoundManager().isActive(sound)) {
            if (sound.isStopped()) {
                sound = new FallingSound(meteor, sound.getPitch());
                SOUNDS.put(meteor, sound);
            }
            Player player = Minecraft.getInstance().player;
            if (player != null && player.distanceToSqr(meteor.getX(), meteor.getY(), meteor.getZ()) < 210 * 210) {
                Minecraft.getInstance().getSoundManager().play(sound);
            }
        }
    }

    public static void stop(EntityMeteor meteor) {
        FallingSound sound = SOUNDS.remove(meteor);
        if (sound != null) sound.finish();
    }

    private static class FallingSound extends AbstractTickableSoundInstance {

        private final EntityMeteor meteor;

        FallingSound(EntityMeteor meteor, float pitch) {
            super(HbmSoundsNT.get("hbm:entity.meteoriteFallingLoop"), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.meteor = meteor;
            this.looping = true;
            this.delay = 0;
            this.pitch = pitch;
            // Issue #271: Vanilla LINEAR only reaches 16 blocks at volume 1 - silence first, then abruptly
            // full volume. The original (AudioWrapper, range 200) fades in over 200 blocks; therefore we
            // compute the attenuation ourselves (NONE = no vanilla attenuation, direction is preserved).
            this.attenuation = SoundInstance.Attenuation.NONE;
            update();
        }

        /** Range of the original AudioWrapper. */
        private static final double RANGE = 200.0;

        private void update() {
            this.x = meteor.getX();
            this.y = meteor.getY() + meteor.getBbHeight() / 2;
            this.z = meteor.getZ();

            // Smooth curve: barely audible in the distance, quadratically louder when approaching.
            Player player = Minecraft.getInstance().player;
            double d = player != null ? Math.sqrt(player.distanceToSqr(this.x, this.y, this.z)) : RANGE;
            double v = Math.max(0.0, 1.0 - d / RANGE);
            this.volume = (float) (v * v);
        }

        void finish() {
            this.stop();
        }

        /** At the edge of the range volume is 0 - start anyway so the sound fades in. */
        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (meteor.isRemoved()) {
                this.stop();
                return;
            }
            update();
        }
    }
}

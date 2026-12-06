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
 * Client-Teil von {@code EntityMeteor}: der Schleifenklang {@code hbm:entity.meteoriteFallingLoop} (Lautstaerke 1,
 * Tonhoehe 0.9-1.1) startet, sobald der Spieler naeher als 210 Bloecke ist, und folgt dem Meteor.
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
            // Issue #271: Vanilla-LINEAR reicht bei Lautstaerke 1 nur 16 Bloecke - erst Stille, dann schlagartig
            // volle Lautstaerke. Das Original (AudioWrapper, Reichweite 200) blendet ueber 200 Bloecke ein; die
            // Abschwaechung rechnen wir deshalb selbst (NONE = keine Vanilla-Abschwaechung, Richtung bleibt).
            this.attenuation = SoundInstance.Attenuation.NONE;
            update();
        }

        /** Reichweite des Original-AudioWrappers. */
        private static final double RANGE = 200.0;

        private void update() {
            this.x = meteor.getX();
            this.y = meteor.getY() + meteor.getBbHeight() / 2;
            this.z = meteor.getZ();

            // Weicher Verlauf: in der Ferne kaum hoerbar, beim Naeherkommen quadratisch lauter.
            Player player = Minecraft.getInstance().player;
            double d = player != null ? Math.sqrt(player.distanceToSqr(this.x, this.y, this.z)) : RANGE;
            double v = Math.max(0.0, 1.0 - d / RANGE);
            this.volume = (float) (v * v);
        }

        void finish() {
            this.stop();
        }

        /** Am Rand der Reichweite ist die Lautstaerke 0 - trotzdem starten, damit der Klang einblendet. */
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

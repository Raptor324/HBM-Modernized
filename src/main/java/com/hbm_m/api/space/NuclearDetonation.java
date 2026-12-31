package com.hbm_m.api.space;

import net.minecraft.world.level.Level;

/**
 * Notification of a nuclear detonation to Space addons (Original {@code CelestialNukeShockHandler.trigger(world, x, z,
 * blastRadius)}: planetary shock in the sky). Server-side only.
 *
 * @param level       detonation level (server)
 * @param x           center X
 * @param y           center Y
 * @param z           center Z
 * @param blastRadius blast radius in blocks (Original {@code params.blastRadius} or {@code EntityNukeExplosionMK5.length})
 * @param kind        detonation source
 */
public record NuclearDetonation(Level level, double x, double y, double z, float blastRadius, Kind kind) {

    /** Source of the message. */
    public enum Kind {
        /** {@code ExplosionNukeSmall} mit {@code miniNuke = true} (Mini-Nukes, Fat-Man-Granaten, Tiny Tot ...). */
        MINI_NUKE,
        /** Large MK5 explosion. HBM does not report it itself yet - the addon detects it via the entity join event. */
        MK5
    }

    /** Listener for {@link SpaceApi#onNuclearDetonation(Listener)} - pure Java interface, loader-neutral. */
    @FunctionalInterface
    public interface Listener {
        void onDetonation(NuclearDetonation detonation);
    }
}

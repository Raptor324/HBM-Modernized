package com.hbm_m.entity.vehicle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.entity.logic.EntityPlaneBase;
import com.hbm_m.entity.missile.MissileAntiBallisticEntity;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.server.missile.MissileTrackBroadcaster;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Luftlage: welche Ziele ein Radar sieht und welche davon eine Bedrohung sind. Gilt fuer die fahrbaren Radare, die
 * Startfahrzeuge und das Bordradar der Su-47.
 *
 * <p>Die Regeln gleichen denen des Pantsir-S1: sinkende Raketen und solche, die in die Naehe zielen, sind Ziele, eigene
 * und verbuendete bleiben unbehelligt.
 */
public final class AirPicture {

    /** Reichweite eines Radarfahrzeugs. */
    public static final double RADAR_RANGE = 12_000.0D;
    /** So nah muss ein Radarfahrzeug stehen, um ein Startfahrzeug zu fuehren. */
    public static final double LINK_RANGE = 256.0D;

    private static final double DEFENDED_RADIUS = 3_000.0D;
    private static final double MIN_ELEVATION = Math.tan(Math.toRadians(-3.0D));
    private static final int SHOTS_PER_TARGET = 2;
    private static final int SHOT_MEMORY = 200;

    /** Ein Fahrzeug, dessen Radar andere fuehren kann. */
    public interface Source {
        boolean isRadarOn();
    }

    private record Shots(int count, long last) {
    }

    /** Schon beschossene Ziele, damit nicht die ganze Batterie auf dasselbe schiesst. */
    private static final Map<UUID, Shots> ENGAGED = new HashMap<>();

    private AirPicture() {
    }

    /** Alles, was im Umkreis fliegt und dem Besitzer nicht gehoert. */
    public static List<Entity> contacts(ServerLevel server, VehicleEntity observer, Vec3 origin, double range) {
        List<Entity> found = new ArrayList<>();
        for (MissileBaseEntity missile : MissileTrackBroadcaster.getActiveMissiles(server)) {
            if (!missile.isRemoved() && !(missile instanceof MissileAntiBallisticEntity) && missile.canBeDetectedByRadar()
                    && visible(origin, missile, range) && !isFriendly(server, observer, missile.getLauncherOwner())) {
                found.add(missile);
            }
        }
        for (Entity entity : server.getAllEntities()) {
            if (entity instanceof EntityPlaneBase plane && plane.isAlive() && !plane.onGround()
                    && visible(origin, plane, range) && !isFriendly(server, observer, plane.getCaller())) {
                found.add(plane);
            } else if (entity instanceof AircraftEntity aircraft && aircraft != observer && !aircraft.isRemoved()
                    && !aircraft.onGround() && !aircraft.isCrashing() && observer.getOwner() != null && aircraft.getOwner() != null
                    && visible(origin, aircraft, range) && !isFriendly(server, observer, aircraft.getOwner())) {
                found.add(aircraft);
            }
        }
        return found;
    }

    /** Raketen im Anflug und feindliche Flugzeuge. Steigende Raketen mit fernem Ziel gehen uns nichts an. */
    public static boolean isThreat(VehicleEntity observer, Entity contact) {
        if (contact instanceof MissileBaseEntity missile && missile.getDeltaMovement().y >= 0.0D) {
            double dx = missile.getImpactX() - observer.getX();
            double dz = missile.getImpactZ() - observer.getZ();
            return dx * dx + dz * dz < DEFENDED_RADIUS * DEFENDED_RADIUS;
        }
        return true;
    }

    @Nullable
    public static Entity nearestThreat(ServerLevel server, VehicleEntity observer, Vec3 origin, double range) {
        Entity best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity contact : contacts(server, observer, origin, range)) {
            double distSq = contact.position().distanceToSqr(origin);
            if (distSq < bestSq && isThreat(observer, contact) && !isEngaged(server, contact)) {
                bestSq = distSq;
                best = contact;
            }
        }
        return best;
    }

    /** Steht ein eigenes Radarfahrzeug in Betrieb nahe genug? */
    public static boolean hasRadarLink(ServerLevel server, VehicleEntity launcher) {
        AABB area = launcher.getBoundingBox().inflate(LINK_RANGE);
        for (VehicleEntity vehicle : server.getEntitiesOfClass(VehicleEntity.class, area)) {
            if (vehicle instanceof Source source && source.isRadarOn()
                    && (vehicle.getOwner() == null || isFriendly(server, launcher, vehicle.getOwner()))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isEngaged(ServerLevel server, Entity target) {
        Shots shots = ENGAGED.get(target.getUUID());
        return shots != null && shots.count() >= SHOTS_PER_TARGET && Math.abs(server.getGameTime() - shots.last()) < SHOT_MEMORY;
    }

    public static void engage(ServerLevel server, Entity target) {
        long now = server.getGameTime();
        for (Iterator<Shots> it = ENGAGED.values().iterator(); it.hasNext();) {
            if (Math.abs(now - it.next().last()) >= SHOT_MEMORY) {
                it.remove();
            }
        }
        Shots shots = ENGAGED.get(target.getUUID());
        ENGAGED.put(target.getUUID(), new Shots(shots == null ? 1 : shots.count() + 1, now));
    }

    private static boolean visible(Vec3 origin, Entity entity, double range) {
        double dx = entity.getX() - origin.x;
        double dz = entity.getZ() - origin.z;
        double flat = dx * dx + dz * dz;
        double dy = entity.getY() - origin.y;
        return flat + dy * dy < range * range && dy > Math.sqrt(flat) * MIN_ELEVATION;
    }

    /** Eigene oder verbuendete Herkunft. Offline-Spieler zaehlen nur ueber die eigene Kennung. */
    private static boolean isFriendly(ServerLevel server, VehicleEntity observer, @Nullable UUID sender) {
        UUID own = observer.getOwner();
        if (own == null || sender == null) {
            return false;
        }
        if (sender.equals(own)) {
            return true;
        }
        Player owner = server.getPlayerByUUID(own);
        Player other = server.getPlayerByUUID(sender);
        return owner != null && other != null && owner.isAlliedTo(other);
    }
}

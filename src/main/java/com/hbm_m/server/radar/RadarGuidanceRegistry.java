package com.hbm_m.server.radar;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.hbm_m.blockentity.machines.MachineRadarBlockEntity;
import com.hbm_m.entity.missile.MissileAntiBallisticEntity;
import com.hbm_m.entity.missile.MissileBaseEntity;
import com.hbm_m.server.missile.MissileTrackBroadcaster;

import dev.architectury.event.events.common.LifecycleEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Lightweight per-dimension registry of active, unjammed radars capable of
 * providing datalink target guidance and INS corrections to ABM interceptors.
 *
 * <p>All lookups are strictly in-memory and never force-load chunks.
 */
public final class RadarGuidanceRegistry {

    private static final Map<ResourceLocation, Map<BlockPos, MachineRadarBlockEntity>> ACTIVE_BY_DIMENSION =
            new ConcurrentHashMap<>();
    private static boolean registered;

    private RadarGuidanceRegistry() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Singleplayer world reloads keep static maps alive in the same JVM;
        // clear stale BlockEntity references whenever a ServerLevel loads.
        LifecycleEvent.SERVER_LEVEL_LOAD.register(level -> {
            Map<BlockPos, MachineRadarBlockEntity> stale =
                    ACTIVE_BY_DIMENSION.remove(level.dimension().location());
            if (stale != null) {
                stale.clear();
            }
        });
    }

    public static void updateRadar(MachineRadarBlockEntity radar) {
        if (radar == null || !(radar.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ResourceLocation dim = level.dimension().location();
        BlockPos pos = radar.getBlockPos();
        if (radar.isGuidanceCapable()) {
            ACTIVE_BY_DIMENSION
                    .computeIfAbsent(dim, k -> new ConcurrentHashMap<>())
                    .put(pos, radar);
        } else {
            Map<BlockPos, MachineRadarBlockEntity> map = ACTIVE_BY_DIMENSION.get(dim);
            if (map != null) {
                map.remove(pos, radar);
            }
        }
    }

    /**
     * Safe to invoke from {@code BlockEntity.setRemoved()}: does not touch
     * {@code level.getBlockState()} or {@code level.getBlockEntity()}.
     */
    public static void unregister(MachineRadarBlockEntity radar) {
        if (radar == null || radar.getLevel() == null) {
            return;
        }
        Map<BlockPos, MachineRadarBlockEntity> map =
                ACTIVE_BY_DIMENSION.get(radar.getLevel().dimension().location());
        if (map != null) {
            map.remove(radar.getBlockPos(), radar);
        }
    }

    @Nullable
    public static MachineRadarBlockEntity getActiveRadar(ServerLevel level, @Nullable BlockPos pos) {
        if (pos == null) {
            return null;
        }
        Map<BlockPos, MachineRadarBlockEntity> map =
                ACTIVE_BY_DIMENSION.get(level.dimension().location());
        if (map == null) {
            return null;
        }
        MachineRadarBlockEntity radar = map.get(pos);
        if (radar == null) {
            return null;
        }
        if (radar.isRemoved() || !radar.isGuidanceCapable()) {
            map.remove(pos, radar);
            return null;
        }
        return radar;
    }

    /**
     * Finds the best active radar to guide an ABM launched from {@code padPos} at {@code (x, z)}.
     *
     * <p>Priority:
     * <ol>
     *   <li>A radar that explicitly links {@code padPos} in one of its link slots (0..7).</li>
     *   <li>An active radar whose horizontal range covers {@code (x, z)}, preferring larger range
     *       and then closer horizontal distance.</li>
     * </ol>
     */
    @Nullable
    public static MachineRadarBlockEntity findCoveringRadar(
            ServerLevel level, @Nullable BlockPos padPos, double x, double z) {
        Map<BlockPos, MachineRadarBlockEntity> map =
                ACTIVE_BY_DIMENSION.get(level.dimension().location());
        if (map == null || map.isEmpty()) {
            return null;
        }

        // First pass: explicit radar_linker slot pointing to the launch pad.
        if (padPos != null) {
            for (MachineRadarBlockEntity radar : map.values()) {
                if (radar.isRemoved() || !radar.isGuidanceCapable()) {
                    continue;
                }
                if (radar.isLinkedToPos(padPos)) {
                    return radar;
                }
            }
        }

        // Second pass: best covering radar by horizontal range, then closest distance.
        MachineRadarBlockEntity best = null;
        int bestRange = -1;
        double bestDistSq = Double.POSITIVE_INFINITY;

        for (MachineRadarBlockEntity radar : map.values()) {
            if (radar.isRemoved() || !radar.isGuidanceCapable()) {
                continue;
            }
            BlockPos rPos = radar.getBlockPos();
            double rx = rPos.getX() + 0.5D;
            double rz = rPos.getZ() + 0.5D;
            int range = radar.getRange();
            if (Math.abs(x - rx) > range || Math.abs(z - rz) > range) {
                continue;
            }
            double dx = x - rx;
            double dz = z - rz;
            double distSq = dx * dx + dz * dz;
            if (range > bestRange || (range == bestRange && distSq < bestDistSq)) {
                best = radar;
                bestRange = range;
                bestDistSq = distSq;
            }
        }
        return best;
    }

    /**
     * Selects the best incoming missile target inside {@code radar}'s horizontal coverage
     * (no upper altitude limit), splitting salvoes across different targets by counting
     * how many other live ABMs are already tracking each missile.
     */
    @Nullable
    public static MissileBaseEntity selectTargetForRadar(
            ServerLevel level,
            MachineRadarBlockEntity radar,
            @Nullable MissileAntiBallisticEntity seeker,
            double abmX,
            double abmY,
            double abmZ) {
        if (radar == null || radar.isRemoved() || !radar.isGuidanceCapable()) {
            return null;
        }

        java.util.Set<MissileBaseEntity> active = MissileTrackBroadcaster.getActiveMissiles(level);
        if (active.isEmpty()) {
            return null;
        }

        // Count existing assignments from other live ABMs for salvo deconfliction.
        Map<MissileBaseEntity, Integer> assignedCounts = new HashMap<>();
        for (MissileBaseEntity m : active) {
            if (m instanceof MissileAntiBallisticEntity other
                    && other != seeker
                    && other.isAlive()
                    && !other.isRemoved()
                    && other.tracking instanceof MissileBaseEntity target
                    && target.isAlive()
                    && !target.isRemoved()) {
                assignedCounts.merge(target, 1, Integer::sum);
            }
        }

        BlockPos rPos = radar.getBlockPos();
        double radarCenterX = rPos.getX() + 0.5D;
        double radarCenterZ = rPos.getZ() + 0.5D;
        double minY = rPos.getY() + MachineRadarBlockEntity.RADAR_BUFFER;
        int range = radar.getRange();

        MissileBaseEntity best = null;
        int bestAssigned = Integer.MAX_VALUE;
        boolean bestDescending = false;
        double bestDistSq = Double.POSITIVE_INFINITY;

        for (MissileBaseEntity m : active) {
            if (m == seeker || !m.isAlive() || m.isRemoved()) {
                continue;
            }
            if (m instanceof MissileAntiBallisticEntity) {
                continue;
            }
            if (!m.canBeDetectedByRadar() || !m.canBeSeenBy(radar)) {
                continue;
            }
            if (Math.abs(m.getX() - radarCenterX) > range || Math.abs(m.getZ() - radarCenterZ) > range) {
                continue;
            }
            if (m.getY() < minY) {
                continue;
            }

            int assigned = assignedCounts.getOrDefault(m, 0);
            boolean descending = m.getDeltaMovement().y <= 0.0D;
            double dx = m.getX() - abmX;
            double dy = m.getY() - abmY;
            double dz = m.getZ() - abmZ;
            double distSq = dx * dx + dy * dy + dz * dz;

            boolean better;
            if (assigned != bestAssigned) {
                better = assigned < bestAssigned;
            } else if (descending != bestDescending) {
                better = descending;
            } else {
                better = distSq < bestDistSq;
            }

            if (better) {
                best = m;
                bestAssigned = assigned;
                bestDescending = descending;
                bestDistSq = distSq;
            }
        }

        return best;
    }
}

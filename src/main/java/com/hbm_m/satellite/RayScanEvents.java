package com.hbm_m.satellite;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 1:1 port of the static event list from {@code SatelliteRayScan} (1.7.10).
 *
 * <p>Every facility that emits something measurable from orbit registers itself here: an electric
 * arc, neutrons from a reactor, high-energy particles from an accelerator, radar or radio waves.
 * The entry expires automatically after the specified time.</p>
 *
 * <p>This is the <b>sending</b> half of the system and complete. The receiving half - the scan
 * satellite {@code NB_RAY_SCANNER}, which queries the list via {@code survey}, {@code count},
 * {@code getinfo}, and {@code getposition} - belongs to the satellite branch, of which this port
 * so far only knows {@link SatelliteHorizons}. Until the scanner arrives, the proper data
 * silently accumulates here; only the receiver is missing.</p>
 */
public final class RayScanEvents {

    private RayScanEvents() {}

    /** Original: {@code MAX_SCAN_RANGE = 250}. */
    public static final int MAX_SCAN_RANGE = 250;

    // Original: the five event types from {@code RayEvent}.
    public static final String INFO_ARC_FLASH = "ARC_FLASH";
    public static final String INFO_NUCLEAR = "NEUTRON_EMISSION";
    public static final String INFO_PARTICLE = "HIGH_ENERGY_PARTICLES";
    public static final String INFO_RADAR = "RADAR_WAVES";
    public static final String INFO_RADIO = "RADIO_WAVES";

    /** Original: {@code LinkedHashMap<DimPos, RayEvent>} - at most one entry per location. */
    private static final Map<DimPos, RayEvent> EVENTS = new LinkedHashMap<>();

    /** Location and dimension of an event - in the original {@code DimPos}. */
    public record DimPos(ResourceKey<Level> dimension, int x, int y, int z) {}

    /** A measured event - in the original the inner class {@code RayEvent}. */
    public record RayEvent(long expiresOn, String info, int x, int z) {}

    /** 1:1-Port von {@code reportEvent}. */
    public static void reportEvent(Level level, BlockPos pos, String info, int lifetime) {
        if (level == null || level.isClientSide()) return;

        EVENTS.put(new DimPos(level.dimension(), pos.getX(), pos.getY(), pos.getZ()),
                new RayEvent(level.getGameTime() + lifetime, info, pos.getX(), pos.getZ()));
    }

    private static boolean registered = false;

    /**
     * Hooks cleanup into the server tick. Original: {@code updateSystem} is called once per
     * second, hence the twenty-tick counter.
     */
    public static void init() {
        if (registered) return;
        registered = true;

        dev.architectury.event.events.common.TickEvent.SERVER_POST.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                updateSystem(level);
                DetectorEvents.updateSystem(level);
            }
        });
    }

    /** 1:1 port of {@code updateSystem} - in the original once per second. */
    public static void updateSystem(Level level) {
        EVENTS.entrySet().removeIf(entry ->
                level.dimension() == entry.getKey().dimension()
                        && level.getGameTime() > entry.getValue().expiresOn());
    }

    /**
     * Everything in this dimension within {@value #MAX_SCAN_RANGE} blocks around the specified
     * point - 1:1 the selection from {@code CMD_SURVEY}.
     */
    public static java.util.List<RayEvent> survey(ResourceKey<Level> dimension, int targetX, int targetZ) {
        java.util.List<RayEvent> results = new java.util.ArrayList<>();

        for (Map.Entry<DimPos, RayEvent> entry : EVENTS.entrySet()) {
            DimPos pos = entry.getKey();
            if (pos.dimension() != dimension) continue;

            int dX = pos.x() - targetX;
            int dZ = pos.z() - targetZ;

            if (dX * dX + dZ * dZ <= MAX_SCAN_RANGE * MAX_SCAN_RANGE) results.add(entry.getValue());
        }
        return results;
    }
}

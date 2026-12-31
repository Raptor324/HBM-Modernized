package com.hbm_m.satellite;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 1:1 port of the static event list from {@code SatelliteDetector} (1.7.10).
 *
 * <p>Every detonation and every strong radiation source registers itself here. The original's
 * trick is <b>built-in inaccuracy</b>: a weak event is reported up to ten thousand blocks off,
 * a strong one only by five hundred. From a neighbor's detonation one can therefore infer the
 * direction, but not the location - that requires a large bomb or multiple measurements.</p>
 *
 * <p>As with {@link RayScanEvents}, this is the <b>sending</b> half and complete; the detector
 * satellite that queries the list belongs to the satellite branch, of which this port so far
 * only knows {@link SatelliteHorizons}.</p>
 */
public final class DetectorEvents {

    private DetectorEvents() {}

    /** Original: a mini nuke remains visible for fifteen seconds. */
    public static final int DURATION_LOW = 15 * 20;
    /** Original: accelerators and radar only half a second. */
    public static final int DURATION_MEDIUM = 20 / 2;
    /** Original: a full-sized nuclear bomb for a full minute. */
    public static final int DURATION_HIGH = 60 * 20;

    public static final double INACCURACY_LOW = 10_000D;
    public static final double INACCURACY_MEDIUM = 2_500D;
    public static final double INACCURACY_HIGH = 500D;

    /** Original: {@code BurstIntensity}. */
    public enum BurstIntensity { LOW, MEDIUM, HIGH }

    /** A reported burst - in the original {@code RadiationBurst}. */
    public record RadiationBurst(ResourceKey<Level> dimension, long expiresOn,
                                 BurstIntensity intensity, int x, int z) {}

    private static final List<RadiationBurst> BURSTS = new ArrayList<>();

    /** 1:1 port of {@code reportEvent} including the scatter in the constructor. */
    public static void reportEvent(Level level, int lifetime, BurstIntensity intensity, double x, double z) {
        if (level == null || level.isClientSide()) return;

        double inaccuracy = switch (intensity) {
            case LOW -> INACCURACY_LOW;
            case MEDIUM -> INACCURACY_MEDIUM;
            case HIGH -> INACCURACY_HIGH;
        };

        int bx = (int) (Math.floor(x) + net.minecraft.util.Mth.clamp(level.getRandom().nextGaussian(), -1.0, 1.0) * inaccuracy);
        int bz = (int) (Math.floor(z) + net.minecraft.util.Mth.clamp(level.getRandom().nextGaussian(), -1.0, 1.0) * inaccuracy);

        BURSTS.add(new RadiationBurst(level.dimension(), level.getGameTime() + lifetime,
                intensity, bx, bz));
    }

    /** 1:1-Port von {@code updateSystem}. */
    public static void updateSystem(Level level) {
        BURSTS.removeIf(b -> level.dimension() == b.dimension() && level.getGameTime() > b.expiresOn());
    }

    /** Everything currently reported in this dimension. */
    public static List<RadiationBurst> bursts(ResourceKey<Level> dimension) {
        List<RadiationBurst> out = new ArrayList<>();
        for (RadiationBurst b : BURSTS) {
            if (b.dimension() == dimension) out.add(b);
        }
        return out;
    }
}

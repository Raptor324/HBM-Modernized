package com.hbm_m.client.compat.dh;

import com.hbm_m.compat.dh.DhCompat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Soft-dependency facade for querying terrain surface height across both loaded
 * vanilla chunks and Distant Horizons LOD terrain.
 *
 * <p>Never imports DH classes directly; compiles cleanly on all targets (including
 * mc26 without DH) and runs safely when DH is absent.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class DhTerrainHeight {

    private DhTerrainHeight() {}

    /**
     * Returns the surface Y coordinate at world {@code (wx, wz)}:
     * <ol>
     *   <li>If the vanilla chunk at {@code (wx, wz)} is loaded and has non-void
     *       terrain, returns {@code level.getHeight(WORLD_SURFACE, bx, bz)}.</li>
     *   <li>Otherwise, if Distant Horizons is active, samples a bilinearly-interpolated
     *       height from the async-prefetched DH LOD section cache (non-blocking).</li>
     *   <li>Falls back to {@code fallbackY} if neither vanilla nor DH has data yet
     *       (never drops to {@code minBuildHeight} = -64 on unloaded chunks).</li>
     * </ol>
     */
    public static double sampleSurfaceY(ClientLevel level, double wx, double wz, double fallbackY) {
        if (level == null) {
            return fallbackY;
        }
        int bx = Mth.floor(wx);
        int bz = Mth.floor(wz);
        if (level.getChunkSource().hasChunk(bx >> 4, bz >> 4)) {
            int h = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz);
            if (h > level.getMinBuildHeight()) {
                return h;
            }
        }
        //? if < 26.1 {
        if (DhCompat.isModPresent() && DhClientState.isActive()) {
            try {
                double dhY = DhTerrainHeightBridge.sampleSurfaceY(level, wx, wz, fallbackY);
                if (Double.isFinite(dhY)) {
                    return dhY;
                }
            } catch (Throwable ignored) {}
        }
        //?}
        return fallbackY;
    }

    /**
     * Asynchronously pre-warms DH LOD height sections around {@code (centerX, centerZ)}
     * out to {@code maxRadiusBlocks}, ordered from the center outward so expanding
     * shockwaves hit pre-cached heights with zero main-thread stalls.
     */
    public static void prefetchRadius(ClientLevel level, double centerX, double centerZ,
                                      double maxRadiusBlocks, double fallbackY) {
        if (level == null || maxRadiusBlocks <= 0.0) {
            return;
        }
        //? if < 26.1 {
        if (DhCompat.isModPresent() && DhClientState.isActive()) {
            try {
                DhTerrainHeightBridge.prefetchRadius(level, centerX, centerZ, maxRadiusBlocks, fallbackY);
            } catch (Throwable ignored) {}
        }
        //?}
    }

    /** Clears cached DH height sections (called on world/player quit). */
    public static void clearCache() {
        //? if < 26.1 {
        if (DhCompat.isModPresent()) {
            try {
                DhTerrainHeightBridge.clearCache();
            } catch (Throwable ignored) {}
        }
        //?}
    }
}

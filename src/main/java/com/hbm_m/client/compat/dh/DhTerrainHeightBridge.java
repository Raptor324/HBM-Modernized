package com.hbm_m.client.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiLevelType;
import com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataCache;
import com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataRepo;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiWorldProxy;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Distant Horizons terrain height query bridge using {@link IDhApiTerrainDataRepo}.
 *
 * <p>Samples 64x64-block DH sections (matching DH's {@code FullDataSourceV2} section
 * size at detail level 6) on a 4-block grid (16x16 = 256 samples = 512 bytes per
 * section) asynchronously on a single daemon worker thread so the client main thread
 * never blocks on DH's {@code getAsync(...).get()} calls. Main-thread lookups perform
 * lock-free bilinear interpolation across the cached grid for smooth shockwave
 * wrapping over DH LOD hills and valleys.</p>
 *
 * <p>Only loaded when DH is present (excluded from mc26 via {@code mc26CompatExcludes}).</p>
 */
@OnlyIn(Dist.CLIENT)
public final class DhTerrainHeightBridge {

    private static final int SECTION_SHIFT = 6; // 64 blocks per DH detail-6 section
    private static final int GRID_SHIFT = 4;    // 16 samples per section axis (4-block step)
    private static final int GRID_SIZE = 1 << GRID_SHIFT;
    private static final int GRID_MASK = GRID_SIZE - 1;
    private static final int STEP_SHIFT = SECTION_SHIFT - GRID_SHIFT; // 2 (step = 4 blocks)
    private static final int STEP_HALF = 1 << (STEP_SHIFT - 1);       // 2 (cell center offset)
    private static final int GRID_CELLS = GRID_SIZE * GRID_SIZE;
    private static final short NO_DATA = Short.MIN_VALUE;
    private static final int MAX_CACHED_SECTIONS = 1024;
    private static final int MAX_PREFETCH_SECTIONS = 256;

    private static final ConcurrentHashMap<Long, short[]> sectionCache = new ConcurrentHashMap<>();
    private static final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    private static volatile WeakReference<ClientLevel> cachedLevelRef = new WeakReference<>(null);
    private static volatile IDhApiLevelWrapper cachedLevelWrapper = null;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hbm-dh-height-prefetch");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    private DhTerrainHeightBridge() {}

    /**
     * Non-blocking bilinear surface height sample at world {@code (wx, wz)}.
     * Returns {@link Double#NaN} if no surrounding DH grid cell is cached yet
     * (and schedules an async fetch for any missing section).
     */
    public static double sampleSurfaceY(ClientLevel level, double wx, double wz, double fallbackY) {
        ensureLevel(level);

        double u = (wx - STEP_HALF) * 0.25;
        double v = (wz - STEP_HALF) * 0.25;
        int gx0 = Mth.floor(u);
        int gz0 = Mth.floor(v);
        double fx = u - gx0;
        double fz = v - gz0;

        double w00 = (1.0 - fx) * (1.0 - fz);
        double w10 = fx * (1.0 - fz);
        double w01 = (1.0 - fx) * fz;
        double w11 = fx * fz;

        double sum = 0.0;
        double totalWeight = 0.0;

        short h00 = sampleGridCell(level, gx0, gz0, fallbackY);
        if (h00 != NO_DATA) {
            sum += h00 * w00;
            totalWeight += w00;
        }
        short h10 = sampleGridCell(level, gx0 + 1, gz0, fallbackY);
        if (h10 != NO_DATA) {
            sum += h10 * w10;
            totalWeight += w10;
        }
        short h01 = sampleGridCell(level, gx0, gz0 + 1, fallbackY);
        if (h01 != NO_DATA) {
            sum += h01 * w01;
            totalWeight += w01;
        }
        short h11 = sampleGridCell(level, gx0 + 1, gz0 + 1, fallbackY);
        if (h11 != NO_DATA) {
            sum += h11 * w11;
            totalWeight += w11;
        }

        return totalWeight > 0.0 ? (sum / totalWeight) : Double.NaN;
    }

    /**
     * Queues async DH section sampling for all 64x64 sections intersecting the
     * circle {@code (centerX, centerZ, maxRadiusBlocks)}, closest sections first.
     */
    public static void prefetchRadius(ClientLevel level, double centerX, double centerZ,
                                      double maxRadiusBlocks, double fallbackY) {
        ensureLevel(level);
        double r = Math.min(maxRadiusBlocks + 64.0, 2560.0);
        int minSecX = Mth.floor(centerX - r) >> SECTION_SHIFT;
        int maxSecX = Mth.floor(centerX + r) >> SECTION_SHIFT;
        int minSecZ = Mth.floor(centerZ - r) >> SECTION_SHIFT;
        int maxSecZ = Mth.floor(centerZ + r) >> SECTION_SHIFT;
        double rSq = r * r;

        List<long[]> pending = new ArrayList<>();
        for (int sx = minSecX; sx <= maxSecX; sx++) {
            double scx = (sx << SECTION_SHIFT) + 32.0 - centerX;
            for (int sz = minSecZ; sz <= maxSecZ; sz++) {
                double scz = (sz << SECTION_SHIFT) + 32.0 - centerZ;
                double distSq = scx * scx + scz * scz;
                if (distSq > rSq) {
                    continue;
                }
                long key = sectionKey(sx, sz);
                if (sectionCache.containsKey(key) || !inFlight.add(key)) {
                    continue;
                }
                pending.add(new long[]{key, sx, sz, (long) distSq});
            }
        }
        if (pending.isEmpty()) {
            return;
        }
        pending.sort(Comparator.comparingLong(a -> a[3]));
        if (pending.size() > MAX_PREFETCH_SECTIONS) {
            for (int i = MAX_PREFETCH_SECTIONS; i < pending.size(); i++) {
                inFlight.remove(pending.get(i)[0]);
            }
            pending = new ArrayList<>(pending.subList(0, MAX_PREFETCH_SECTIONS));
        }

        final List<long[]> batch = pending;
        final int ceilingLimit = Mth.floor(fallbackY) + 48;
        WORKER.execute(() -> fetchSectionsBatch(level, batch, ceilingLimit));
    }

    public static void clearCache() {
        sectionCache.clear();
        inFlight.clear();
        cachedLevelWrapper = null;
        cachedLevelRef = new WeakReference<>(null);
    }

    private static short sampleGridCell(ClientLevel level, int gx, int gz, double fallbackY) {
        int secX = gx >> GRID_SHIFT;
        int secZ = gz >> GRID_SHIFT;
        long key = sectionKey(secX, secZ);
        short[] grid = sectionCache.get(key);
        if (grid == null) {
            if (inFlight.add(key)) {
                final int ceilingLimit = Mth.floor(fallbackY) + 48;
                List<long[]> single = List.of(new long[]{key, secX, secZ, 0L});
                WORKER.execute(() -> fetchSectionsBatch(level, single, ceilingLimit));
            }
            return NO_DATA;
        }
        return grid[((gz & GRID_MASK) << GRID_SHIFT) | (gx & GRID_MASK)];
    }

    private static void fetchSectionsBatch(ClientLevel level, List<long[]> batch, int ceilingLimit) {
        IDhApiTerrainDataRepo repo = DhApi.Delayed.terrainRepo;
        if (repo == null) {
            releaseInFlight(batch);
            return;
        }
        IDhApiLevelWrapper wrapper = resolveLevelWrapper(level);
        if (wrapper == null) {
            releaseInFlight(batch);
            return;
        }
        boolean hasCeiling = false;
        try {
            hasCeiling = wrapper.hasCeiling();
        } catch (Throwable ignored) {}

        try (IDhApiTerrainDataCache cache = repo.createSoftCache()) {
            for (long[] entry : batch) {
                long key = entry[0];
                try {
                    if (cachedLevelRef.get() != level) {
                        break;
                    }
                    int secX = (int) entry[1];
                    int secZ = (int) entry[2];
                    short[] grid = sampleSectionGrid(repo, wrapper, cache, secX, secZ, hasCeiling, ceilingLimit);
                    if (sectionCache.size() >= MAX_CACHED_SECTIONS) {
                        sectionCache.clear();
                    }
                    sectionCache.put(key, grid);
                } catch (Throwable ignored) {
                } finally {
                    inFlight.remove(key);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            releaseInFlight(batch);
        }
    }

    private static short[] sampleSectionGrid(IDhApiTerrainDataRepo repo, IDhApiLevelWrapper wrapper,
                                             IDhApiTerrainDataCache cache, int secX, int secZ,
                                             boolean hasCeiling, int ceilingLimit) {
        short[] grid = new short[GRID_CELLS];
        int baseX = secX << SECTION_SHIFT;
        int baseZ = secZ << SECTION_SHIFT;
        for (int gz = 0; gz < GRID_SIZE; gz++) {
            int bz = baseZ + (gz << STEP_SHIFT) + STEP_HALF;
            int row = gz << GRID_SHIFT;
            for (int gx = 0; gx < GRID_SIZE; gx++) {
                int bx = baseX + (gx << STEP_SHIFT) + STEP_HALF;
                grid[row | gx] = queryColumnTopY(repo, wrapper, cache, bx, bz, hasCeiling, ceilingLimit);
            }
        }
        return grid;
    }

    private static short queryColumnTopY(IDhApiTerrainDataRepo repo, IDhApiLevelWrapper wrapper,
                                         IDhApiTerrainDataCache cache, int bx, int bz,
                                         boolean hasCeiling, int ceilingLimit) {
        try {
            DhApiResult<DhApiTerrainDataPoint[]> result = repo.getColumnDataAtBlockPos(wrapper, bx, bz, cache);
            if (result == null || !result.success || result.payload == null || result.payload.length == 0) {
                return NO_DATA;
            }
            int bestTop = Integer.MIN_VALUE;
            for (DhApiTerrainDataPoint pt : result.payload) {
                if (pt == null || pt.blockStateWrapper == null || pt.blockStateWrapper.isAir()) {
                    continue;
                }
                int top = pt.topYBlockPos;
                if (hasCeiling && top > ceilingLimit) {
                    continue;
                }
                if (top > bestTop) {
                    bestTop = top;
                }
            }
            if (bestTop == Integer.MIN_VALUE) {
                return NO_DATA;
            }
            return (short) Mth.clamp(bestTop, Short.MIN_VALUE + 1, Short.MAX_VALUE);
        } catch (Throwable ignored) {
            return NO_DATA;
        }
    }

    private static IDhApiLevelWrapper resolveLevelWrapper(ClientLevel level) {
        IDhApiLevelWrapper existing = cachedLevelWrapper;
        if (existing != null && cachedLevelRef.get() == level) {
            return existing;
        }
        IDhApiWorldProxy worldProxy = DhApi.Delayed.worldProxy;
        if (worldProxy == null) {
            return null;
        }
        try {
            if (!worldProxy.worldLoaded()) {
                return null;
            }
            String dimFull = level.dimension().location().toString();
            String dimPath = level.dimension().location().getPath();
            IDhApiLevelWrapper fallbackClient = null;
            IDhApiLevelWrapper fallbackDim = null;
            for (IDhApiLevelWrapper w : worldProxy.getAllLoadedLevelWrappers()) {
                if (w == null) {
                    continue;
                }
                if (w.getWrappedMcObject() == level) {
                    cachedLevelWrapper = w;
                    return w;
                }
                if (w.getLevelType() == EDhApiLevelType.CLIENT_LEVEL) {
                    if (fallbackClient == null) {
                        fallbackClient = w;
                    }
                    String name = w.getDimensionName();
                    if (name != null && (name.equalsIgnoreCase(dimFull) || name.equalsIgnoreCase(dimPath)
                            || name.toLowerCase().contains(dimPath.toLowerCase()))) {
                        fallbackDim = w;
                    }
                }
            }
            IDhApiLevelWrapper chosen = fallbackDim != null ? fallbackDim : fallbackClient;
            if (chosen != null) {
                cachedLevelWrapper = chosen;
            }
            return chosen;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void ensureLevel(ClientLevel level) {
        if (cachedLevelRef.get() != level) {
            sectionCache.clear();
            inFlight.clear();
            cachedLevelWrapper = null;
            cachedLevelRef = new WeakReference<>(level);
        }
    }

    private static void releaseInFlight(List<long[]> batch) {
        for (long[] entry : batch) {
            inFlight.remove(entry[0]);
        }
    }

    private static long sectionKey(int secX, int secZ) {
        return (((long) secX) << 32) | (secZ & 0xFFFFFFFFL);
    }
}

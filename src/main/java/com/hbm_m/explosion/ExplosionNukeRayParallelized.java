// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-FileCopyrightText: 2026 mlbv <51232730+mlbv@users.noreply.github.com>
// SPDX-License-Identifier: LGPL-3.0-only
// Ported from the NTM Next project (MK5 crater generation system).
package com.hbm_m.explosion;

import static com.hbm_m.util.UnsafeHolder.U;
import static com.hbm_m.util.UnsafeHolder.fieldOffset;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.LevelHooks;

import it.unimi.dsi.fastutil.ints.Int2DoubleMap;
import it.unimi.dsi.fastutil.ints.Int2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import com.hbm_m.platform.BlastGenerationHooks;
import com.hbm_m.explosion.W1ProtoCarver.Rejection;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * Многопоточный DDA-движок MK5 (алгоритмы 1 и 2). Лучи аналитические —
 * направление вычисляется из индекса по золотому углу, никаких списков лучей
 * в памяти нет. Деструкция накапливается per-chunk (битсет или агрегат урона),
 * чанки грузятся по требованию с жёстким капом in-flight: незагруженный чанк
 * приостанавливает только конкретные лучи, а не весь взрыв.
 *
 * <p>Публикация вырезанного: снапшот секций снимается на серверном потоке,
 * правится рабочими и публикуется со сверкой поколений секций; свет, heightmap
 * и рассылка запускаются по мере готовности каждого чанка.
 */
public class ExplosionNukeRayParallelized
        implements IExplosionRay, BombForkJoinPool.IJobCancellable {

    private static long nextCacheEpoch;
    private final long cacheEpoch = allocateCacheEpoch();

    private static synchronized long allocateCacheEpoch() {
        return ++nextCacheEpoch;
    }

    static int rayMemoryCap() {
        return rayMemoryCap(0, 0);
    }

    /**
     * Кап числа лучей под реально доступную кучу (с резервом под клиент/сервер и
     * структуры чанков). 16 байт на приостановленный луч плюс запас для
     * локальных пакетов и копий при передаче между потоками.
     */
    static int rayMemoryCap(int estimatedChunkCount, int bitsetSize) {
        Runtime rt = Runtime.getRuntime();
        long maxMem = rt.maxMemory();
        long usedMem = Math.max(0L, rt.totalMemory() - rt.freeMemory());
        long available = Math.max(0L, maxMem - usedMem);
        // Берём не больше 35% реально свободной памяти и не больше 20% всей кучи,
        // чтобы оставить запас клиенту (рендер/моды), серверу и GC.
        long explosionBudget = Math.min((available * 35L) / 100L, maxMem / 5L);
        long bitsetBytes = (((long) bitsetSize + 63L) >>> 6) * 8L;
        long perChunkBytes = bitsetBytes + 16_384L; // ConcurrentBitSet + ChunkResistanceSnapshot
        long chunkReserve = Math.min(explosionBudget / 2L, (long) estimatedChunkCount * perChunkBytes);
        long rayBudget = Math.max(0L, explosionBudget - chunkReserve);
        long byMemory = rayBudget / 24L;
        long cap = Math.max(500_000L, byMemory);
        return (int) Math.min(Integer.MAX_VALUE - 8L, cap);
    }

    static final int SUB_MASK_SIZE = 16 * 16 * 16;
    static final float NUKE_RESISTANCE_CUTOFF = 2_000_000F;
    static final float INITIAL_ENERGY_FACTOR = 0.3F;
    static final double RESOLUTION_FACTOR = 1.0;
    static final int LUT_RESISTANCE_BINS = 256;
    static final int LUT_DISTANCE_BINS = 256;
    static final float LUT_MAX_RESISTANCE = 100.0F;
    static final float[][] ENERGY_LOSS_LUT = new float[LUT_RESISTANCE_BINS][LUT_DISTANCE_BINS];
    static final float DAMAGE_PER_BLOCK = 0.50F;
    static final float DAMAGE_THRESHOLD_MULT = 1.00F;
    static final float LOW_R_BOUND = 0.25F;
    static final float LOW_R_PASS_LENGTH_BREAK = 0.75F;
    static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

    static final double RAY_DIRECTION_EPSILON = 1e-6;
    static final double PROCESSING_EPSILON = 1e-9;
    static final float MIN_EFFECTIVE_DIST_FOR_ENERGY_CALC = 0.01f;

    // Индекс направления, локальная позиция, энергия и расстояние (float).
    private static final int RAY_STRIDE = 4;
    private static final int RAY_PAGE = 32768;

    static final int EMPTY_CACHE_SHIFT = 7;
    static final ThreadLocal<EmptySubMaskCache> TL_EMPTY_CACHE =
            ThreadLocal.withInitial(EmptySubMaskCache::new);
    static final int RES_CACHE_SHIFT = 7;
    static final ThreadLocal<DecodedSection[]> TL_RES_CACHE =
            ThreadLocal.withInitial(() -> new DecodedSection[1 << RES_CACHE_SHIFT]);

    static final ThreadLocal<BlockPos.MutableBlockPos> TL_POS =
            ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    static final ThreadLocal<LocalAgg> TL_LOCAL_AGG = ThreadLocal.withInitial(LocalAgg::new);
    static final TLPool<IntDoubleAccumulator> ACC_POOL =
            new TLPool<>(IntDoubleAccumulator::new, IntDoubleAccumulator::clear, 64, 4096);
    static final TLPool<LongArrayList> LONG_LIST_POOL =
            new TLPool<>(() -> new LongArrayList(64), LongArrayList::clear, 8, 512);
    static final TLPool<IntArrayList> INT_LIST_POOL =
            new TLPool<>(() -> new IntArrayList(64), IntArrayList::clear, 16, 512);
    static final TLPool<Long2ObjectOpenHashMap<BlockState>> LONG2OBJECT_POOL =
            new TLPool<>(Long2ObjectOpenHashMap::new, Long2ObjectOpenHashMap::clear, 4, 256);

    static final long OFF_MAP_ACQUIRED = fieldOffset(ExplosionNukeRayParallelized.class, "mapAcquired");
    static final long OFF_CONSOLIDATION_STARTED =
            fieldOffset(ExplosionNukeRayParallelized.class, "consolidationStarted");
    static final long OFF_PENDING_RAYS = fieldOffset(ExplosionNukeRayParallelized.class, "pendingRays");
    static final long OFF_ACTIVE_WORKER_TASKS =
            fieldOffset(ExplosionNukeRayParallelized.class, "activeWorkerTasks");
    private static final long OFF_ADMISSION_PUMP_QUEUED =
            fieldOffset(ExplosionNukeRayParallelized.class, "admissionPumpQueued");
    static final long OFF_FAILURE = fieldOffset(ExplosionNukeRayParallelized.class, "failure");
    static final long OFF_WORKER_CLEANUP =
            fieldOffset(ExplosionNukeRayParallelized.class, "workerCleanupDone");
    static final long OFF_PENDING_POST_LOAD_WORK =
            fieldOffset(ExplosionNukeRayParallelized.class, "pendingPostLoadWork");
    static final long OFF_FINISH_QUEUED = fieldOffset(ExplosionNukeRayParallelized.class, "finishQueued");
    static final long OFF_COLLECT_FINISHED =
            fieldOffset(ExplosionNukeRayParallelized.class, "collectFinished");
    static final long OFF_CONSOLIDATION_FINISHED =
            fieldOffset(ExplosionNukeRayParallelized.class, "consolidationFinished");
    static final long OFF_DESTROY_FINISHED =
            fieldOffset(ExplosionNukeRayParallelized.class, "destroyFinished");
    static final long OFF_POOL_ACQUIRED = fieldOffset(ExplosionNukeRayParallelized.class, "poolAcquired");
    static final long OFF_JOB_REGISTERED = fieldOffset(ExplosionNukeRayParallelized.class, "jobRegistered");

    static {
        for (int r = 0; r < LUT_RESISTANCE_BINS; r++) {
            float resistance = (r / (float) (LUT_RESISTANCE_BINS - 1)) * LUT_MAX_RESISTANCE;
            for (int d = 0; d < LUT_DISTANCE_BINS; d++) {
                float distFrac = d / (float) (LUT_DISTANCE_BINS - 1);
                ENERGY_LOSS_LUT[r][d] = (float) (Math.pow(resistance + 1.0, 3.0 * distFrac) - 1.0);
            }
        }
    }

    final ServerLevel world;
    final double explosionX, explosionY, explosionZ;
    final double invRadius, invRayIndexScale;
    final int originX, originY, originZ;
    final int radius;
    final int strength;
    private final CraterGeometryProbe geometry;
    final int worldHeight;
    final int worldMinY;
    final int bitsetSize;
    final int subchunkPerChunk;
    final NonBlockingHashMapLong<ConcurrentBitSet> destructionMap;
    final NonBlockingHashMapLong<ChunkAgg> aggMap;
    final NonBlockingHashMapLong<ChunkResistanceSnapshot> resistanceCache;
    final NonBlockingHashMapLong<java.util.ArrayList<int[]>> waitingRoom;
    final MpscLongQueue chunkLoadQueue;

    // Retain the publication's 3x3 tickets until all boundary updates have run.
    private final java.util.ArrayDeque<BoundaryUpdates> boundaries = new java.util.ArrayDeque<>();
    private record BoundaryUpdates(long chunk, int tickets, LongArrayList positions) {}
    final int algorithm;
    private final BlastFeatureWindow features;
    private final LongOpenHashSet features3x3Ready = new LongOpenHashSet();
    private final LongOpenHashSet deferred = new LongOpenHashSet();
    private final int[] rejections = new int[Rejection.values().length];
    private final Long2IntOpenHashMap attempts = new Long2IntOpenHashMap();
    private final it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue candidates =
            new it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue(this::compareCandidate);
    private int retries;
    private boolean fallbackPhase;

    private static final boolean SECTOR_READS = Boolean.getBoolean("hbm.mk5SectorReads");

    // Order rays around each annulus. A fixed comparator keeps the heap valid as
    // the frontier moves. Opposite sides of an x tile used to alternate repeatedly.
    private int compareCandidate(long a, long b) {
        if (SECTOR_READS) {
            long da = distanceSq(a), db = distanceSq(b);
            int ring = Long.compare(da >>> 7, db >>> 7);
            if (ring != 0) return ring;
            long ax = ChunkPos.getX(a) - (originX >> 4), az = ChunkPos.getZ(a) - (originZ >> 4);
            long bx = ChunkPos.getX(b) - (originX >> 4), bz = ChunkPos.getZ(b) - (originZ >> 4);
            if (da == 0 || db == 0) return Long.compare(da, db);
            boolean lowA = az < 0 || (az == 0 && ax < 0);
            boolean lowB = bz < 0 || (bz == 0 && bx < 0);
            if (lowA != lowB) return lowA ? 1 : -1;
            int angle = Long.compare(az * bx, ax * bz);
            return angle != 0 ? angle : Long.compare(da, db);
        }
        int band = Long.compare(distanceSq(a) >>> 7, distanceSq(b) >>> 7);
        if (band != 0) return band;
        int dx = Integer.compare(ChunkPos.getX(a) >> 3, ChunkPos.getX(b) >> 3);
        if (dx != 0) return dx;
        int dz = Integer.compare(ChunkPos.getZ(a) >> 3, ChunkPos.getZ(b) >> 3);
        return dz != 0 ? dz : Long.compare(distanceSq(a), distanceSq(b));
    }
    private long startedNs, firstCarveNs, fallbackNs;
    private final StringBuilder benchmarkChunks = System.getProperty("hbm.mk5Client") == null ? null : new StringBuilder();
    private int benchmarkNoiseDrops;

    private void recordBenchmarkChunk(long key, int path) {
        var observer = captureObserver;
        if (observer != null) observer.chunk(world, key, path);
        if (benchmarkChunks != null) benchmarkChunks.append(key).append(',').append(path)
                .append(',').append(System.currentTimeMillis()).append('\n');
    }

    public int benchmarkReads() {
        return features == null ? chunksLoadedCounter : w1Read + w0Read;
    }

    public String benchmarkChunks() {
        if (benchmarkChunks != null) MainRegistry.LOGGER.info("[MK5-HEAP] noiseDrops={}", benchmarkNoiseDrops);
        return benchmarkChunks == null ? "" : benchmarkChunks.toString();
    }

    public interface CaptureObserver {
        void chunk(ServerLevel level, long key, int path);
        void update(ServerLevel level, String stage, int rays, int waiting, int workers, int claims);
    }

    public static volatile CaptureObserver captureObserver;

    private void captureStage(String stage) {
        var observer = captureObserver;
        if (observer != null) observer.update(world, stage, (int)pendingRays, waitingRoom.size(), activeWorkerTasks, ticketedChunks.size());
    }
    private volatile long collectedNs;
    private int w1Read, w0Read, w1Carved, w0Carved;
    private static final boolean W2 = Boolean.parseBoolean(System.getProperty("hbm.mk5W2", "true"));
    private final int[] sampledChunks = new int[6];
    private final java.util.concurrent.atomic.AtomicIntegerArray contacts = new java.util.concurrent.atomic.AtomicIntegerArray(6);
    private long snapshotNs, packedBytes, savedBytes;

    private int ring(long key) {
        long d = distanceSq(key);
        return d <= 256 ? 0 : d <= 1024 ? 1 : d <= 2116 ? 2 : d <= 2500 ? 3 : d <= 3136 ? 4 : 5;
    }
    private BlockPos diskMarker;

    public BlockPos diskMarker() { return diskMarker; }
    final int rayCount;

    private final Long2ObjectOpenHashMap<CompletableFuture<LevelChunk>> chunksInFlight =
            new Long2ObjectOpenHashMap<>();

    private final LongArrayList ticketsPendingFlush = new LongArrayList();

    /** Рефкаунт активных BLAST_LOAD тикетов этого взрыва (строго на серверном потоке). */
    private final Long2IntOpenHashMap ticketedChunks = new Long2IntOpenHashMap();
    /** Чанки, удерживающие load-тикет до завершения harvestLoadedChunks (идемпотентность). */
    private final LongOpenHashSet loadTicketed = new LongOpenHashSet();
    private final LongLinkedOpenHashSet warmChunks = new LongLinkedOpenHashSet();
    private final int warmLimit = (int) Math.min(1024, Runtime.getRuntime().maxMemory() >>> 23);
    private boolean finalWindow;
    private long nextFrontierCheck;
    private long closedDistanceSq = -1;
    private int publishedCount;
    private volatile long[] carveKeys;
    private int carveCursor;
    private int activeCarveChunks;
    // Server thread. Keep the original closed masks until the async W0 publications arrive.
    private final Long2ObjectOpenHashMap<ConcurrentBitSet> publishingMasks = new Long2ObjectOpenHashMap<>();
    private int skippedWater, skippedLava;

    private boolean onlyDoomedFluid(BlockPos pos) {
        if (algorithm != 1 || features == null) return false;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if ((x & 15) != 0 && (x & 15) != 15 && (z & 15) != 0 && (z & 15) != 15) return false;
        if (y <= worldMinY || y >= worldMinY + worldHeight - 1) return false;
        long center = ChunkPos.asLong(x >> 4, z >> 4);
        boolean water = false, lava = false;
        for (int i = 0; i < 6; i++) {
            int nx = x + (i == 0 ? -1 : i == 1 ? 1 : 0);
            int nz = z + (i == 2 ? -1 : i == 3 ? 1 : 0);
            int ny = y + (i == 4 ? -1 : i == 5 ? 1 : 0);
            long key = ChunkPos.asLong(nx >> 4, nz >> 4);
            var chunk = BlastChunkUtil.liveChunkNow(world, key);
            if (chunk == null) return false;
            var section = chunk.getSections()[(ny - worldMinY) >> 4];
            var state = section.getBlockState(nx & 15, ny & 15, nz & 15);
            // A strip of water/lava along a chunk seam commonly rests on rock.
            // These inert vanilla neighbours have no shape or neighbour callback.
            // Keep the normal path for gravity blocks, waterlogging, redstone
            // and any surviving fluid. A masked fluid is still required below.
            if (state.isAir() || state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)
                    || state.is(Blocks.GRANITE) || state.is(Blocks.DIORITE) || state.is(Blocks.ANDESITE)
                    || state.is(Blocks.TUFF) || state.is(Blocks.DIRT) || state.is(Blocks.SANDSTONE)
                    || state.is(Blocks.NETHERRACK)) continue;
            if (key == center) return false;
            if (state.is(Blocks.WATER)) water = true;
            else if (state.is(Blocks.LAVA)) lava = true;
            else return false;
            var mask = publishingMasks.get(key);
            if (mask == null) mask = destructionMap.get(key);
            if (mask == null || !mask.get(((ny - worldMinY) << 8) | ((nz & 15) << 4) | (nx & 15))) return false;
        }
        if (water) skippedWater++;
        if (lava) skippedLava++;
        return water || lava;
    }
    private volatile boolean notificationTicketsPendingFlush;
    private volatile int notificationAdmissionVersion;
    ForkJoinPool pool;
    private BulkSectionUpdates sectionUpdates;
    private volatile Throwable failure;
    private volatile int activeWorkerTasks;
    private volatile long admissionDeadline;
    private volatile int admissionPumpQueued;
    private volatile boolean cancelling;
    private boolean mainCleanupDone;
    private volatile int workerCleanupDone;
    NonBlockingHashMapLong<LevelChunk> mirror;
    volatile UUID detonator;
    @SuppressWarnings("unused")
    volatile int mapAcquired,
            consolidationStarted,
            finishQueued,
            pendingRays,
            pendingPostLoadWork,
            collectFinished,
            consolidationFinished,
            destroyFinished,
            poolAcquired,
            jobRegistered;
    volatile boolean isContained = true;

    public ExplosionNukeRayParallelized(
            Level world, double x, double y, double z, int strength, int radius, int algorithm) {
        if (!(world instanceof ServerLevel server)) {
            throw new IllegalArgumentException("ExplosionNukeRayParallelized requires a ServerLevel");
        }
        this.world = server;
        features = BlastGenerationHooks.enabled() ? new BlastFeatureWindow(server, this::requestChunkPump) : null;
        this.algorithm = algorithm;
        explosionX = x;
        explosionY = y;
        explosionZ = z;
        originX = (int) Math.floor(x);
        originY = (int) Math.floor(y);
        originZ = (int) Math.floor(z);
        this.strength = strength;
        this.radius = radius;
        invRadius = radius > 0 ? 1.0 / radius : 0.0;

        this.worldMinY = LevelHooks.minY(server);
        this.worldHeight = LevelHooks.worldHeight(server);
        this.subchunkPerChunk = worldHeight >> 4;
        this.bitsetSize = 16 * worldHeight * 16;

        int estimatedChunkCount = Math.max(16, count(false));
        int rayMemoryCap = rayMemoryCap(estimatedChunkCount, bitsetSize);
        rayCount = Math.min(
                rayMemoryCap, Math.max(0, (int) (2.5 * Math.PI * strength * strength * RESOLUTION_FACTOR)));
        if (rayCount == rayMemoryCap) {
            Runtime rt = Runtime.getRuntime();
            long usedMB = Math.max(0L, rt.totalMemory() - rt.freeMemory()) >> 20;
            MainRegistry.LOGGER.warn(
                    "[NUKE MK5 ENGINE] ray count capped to {} by heap budget (used={}/{} MB, craterChunks~{}); crater rim may be coarser",
                    rayCount, usedMB, rt.maxMemory() >> 20, estimatedChunkCount);
        }
        invRayIndexScale = rayCount > 1 ? 1.0 / (rayCount - 1) : 0.0;
        geometry = CraterGeometryProbe.open(x, y, z, worldMinY, rayCount);
        pendingRays = rayCount;

        int initialChunkCap = Math.min(4096, capFor(estimatedChunkCount));
        destructionMap = new NonBlockingHashMapLong<>(initialChunkCap);
        aggMap = new NonBlockingHashMapLong<>(algorithm == 2 ? initialChunkCap : 16);
        resistanceCache = new NonBlockingHashMapLong<>(initialChunkCap);
        waitingRoom = new NonBlockingHashMapLong<>(Math.min(4096, initialChunkCap));

        chunkLoadQueue = new MpscLongQueue();

        MainRegistry.LOGGER.info(
                "[NUKE MK5 ENGINE] init: rays={}, craterChunks~{}, algorithm={}, minY={}, height={}, mirror chunks loaded now, pool will start with parallelism from config bombMaxThreads",
                rayCount, estimatedChunkCount, algorithm, worldMinY, worldHeight);

        initializeAndStartWorkers();
    }

    static int capFor(int n) {
        int c = 1;
        while (c < n) c <<= 1;
        return Math.max(16, c);
    }

    static int ceilPow2(int x) {
        if (x <= 1) return 1;
        int hb = Integer.highestOneBit(x - 1);
        int r = hb << 1;
        return r > 0 ? r : (1 << 30);
    }

    static float getNukeResistance(BlockState state) {
        return ExplosionNukeRayBatched.getNukeResistance(state);
    }

    static double getEnergyLossFactor(float resistance, double distFrac) {
        if (resistance >= NUKE_RESISTANCE_CUTOFF) return resistance;
        if (resistance <= 0) return 0.0;
        if (resistance > LUT_MAX_RESISTANCE) return Math.pow(resistance + 1.0, 3.0 * distFrac) - 1.0;
        int rBin = (int) (resistance * (LUT_RESISTANCE_BINS - 1) / LUT_MAX_RESISTANCE);
        if (rBin == 0 && resistance > 0) return Math.pow(resistance + 1.0, 3.0 * distFrac) - 1.0;
        int dBin = (int) (distFrac * (LUT_DISTANCE_BINS - 1));
        return ENERGY_LOSS_LUT[rBin][dBin];
    }


    static long emptySubMask(EmptySubMaskCache cache, LevelChunkSection[] sections) {
        int slot = (System.identityHashCode(sections) * 0x9E3775CD) >>> (32 - EMPTY_CACHE_SHIFT);
        if (cache.arrays[slot] == sections) return cache.masks[slot];
        long mask = 0;
        int counted = Math.min(sections.length, Long.SIZE);
        for (int i = 0; i < counted; i++) {
            if (sections[i].hasOnlyAir()) mask |= (1L << i);
        }
        cache.arrays[slot] = sections;
        cache.masks[slot] = mask;
        return mask;
    }

    static final class EmptySubMaskCache {
        long epoch;
        final LevelChunkSection[][] arrays = new LevelChunkSection[1 << EMPTY_CACHE_SHIFT][];
        final long[] masks = new long[1 << EMPTY_CACHE_SHIFT];
    }

    static DecodedSection resolveDecoded(DecodedSection[] cache, LevelChunkSection section) {
        int slot = (System.identityHashCode(section) * 0x9E3775CD) >>> (32 - RES_CACHE_SHIFT);
        DecodedSection ds = cache[slot];
        if (ds == null) {
            ds = new DecodedSection();
            cache[slot] = ds;
        }
        if (ds.section != section) ds.decode(section);
        return ds;
    }

    int count(boolean perSubchunk) {
        int cr = (radius + 15) >> 4;
        int minCX = (originX >> 4) - cr;
        int maxCX = (originX >> 4) + cr;
        int minCZ = (originZ >> 4) - cr;
        int maxCZ = (originZ >> 4) + cr;
        int minSubY = Math.max(0, ((originY - radius) - worldMinY) >> 4);
        int maxSubY = Math.min(subchunkPerChunk - 1, ((originY + radius) - worldMinY) >> 4);
        if (minSubY > maxSubY) return 0;
        double R2 = (radius + 14) * (radius + 14);
        int total = 0;
        for (int cx = minCX; cx <= maxCX; cx++) {
            double dx = ((cx << 4) + 8) - explosionX;
            double dx2 = dx * dx;
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                double dz = ((cz << 4) + 8) - explosionZ;
                double base = dx2 + dz * dz;
                if (base > R2) continue;
                double ry = Math.sqrt(R2 - base);
                int firstY = (int) Math.ceil(((explosionY - ry) - worldMinY - 8.0) / 16.0);
                int lastY = (int) Math.floor(((explosionY + ry) - worldMinY - 8.0) / 16.0);
                if (firstY < minSubY) firstY = minSubY;
                if (lastY > maxSubY) lastY = maxSubY;
                if (perSubchunk) {
                    int countY = lastY - firstY + 1;
                    if (countY > 0) total += countY;
                } else if (lastY >= firstY) total++;
            }
        }
        return total;
    }

    void initializeAndStartWorkers() {
        if (rayCount <= 0) {
            U.putIntVolatile(this, OFF_COLLECT_FINISHED, 1);
            U.putIntVolatile(this, OFF_CONSOLIDATION_FINISHED, 1);
            U.putIntVolatile(this, OFF_DESTROY_FINISHED, 1);
            return;
        }
        if (U.compareAndSwapInt(this, OFF_POOL_ACQUIRED, 0, 1)) {
            pool = BombForkJoinPool.acquire();
        }
        registerJobIfNeeded();
        mirror = BlastChunkUtil.acquireMirrorMap(world);
        U.putIntVolatile(this, OFF_MAP_ACQUIRED, 1);
        ForkJoinPool p = pool;
        MainRegistry.LOGGER.info(
                "[NUKE MK5 ENGINE] workers started: parallelism={}, mirrorChunks={}",
                p.getParallelism(), mirror.size());
        sectionUpdates = new BulkSectionUpdates(world, p, this::fail);
        submitWorker(
                p,
                () -> {
                    if (destroyFinished != 0) return;
                    new RayTracerTask(0, rayCount, Math.min(RAY_PAGE, computeTaskGrain(rayCount, 512))).invoke();
                });
    }

    private boolean submitWorker(ForkJoinPool executor, Runnable work) {
        U.getAndAddInt(this, OFF_ACTIVE_WORKER_TASKS, 1);
        if (cancelling) {
            workerFinished();
            return false;
        }
        try {
            executor.submit(
                    () -> {
                        try {
                            work.run();
                        } catch (Throwable cause) {
                            fail(cause);
                        } finally {
                            workerFinished();
                        }
                    });
            return true;
        } catch (RuntimeException | Error cause) {
            workerFinished();
            fail(cause);
            return false;
        }
    }

    private void workerFinished() {
        if (U.getAndAddInt(this, OFF_ACTIVE_WORKER_TASKS, -1) == 1) {
            if (cancelling) finishCancellation();
            else if (pendingRays == 0) onAllRaysFinished();
        }
    }

    private void fail(Throwable cause) {
        if (U.compareAndSwapObject(this, OFF_FAILURE, null, cause)) {
            world.getServer()
                    .execute(
                            () -> {
                                MainRegistry.LOGGER.error(
                                        "Nuclear terrain work failed in {} at {}, {}, {}",
                                        world.dimension().location(),
                                        originX,
                                        originY,
                                        originZ,
                                        cause);
                                cancel();
                            });
        }
    }

    void releasePoolIfHeld() {
        unregisterJobIfNeeded();
        if (U.getAndSetInt(this, OFF_POOL_ACQUIRED, 0) != 0) {
            BombForkJoinPool.release(pool);
            pool = null;
        }
    }

    void registerJobIfNeeded() {
        if (U.compareAndSwapInt(this, OFF_JOB_REGISTERED, 0, 1)) {
            BombForkJoinPool.register(pool, world.dimension().location(), this);
        }
    }

    void unregisterJobIfNeeded() {
        if (U.getAndSetInt(this, OFF_JOB_REGISTERED, 0) != 0) {
            BombForkJoinPool.unregister(pool, world.dimension().location(), this);
        }
    }


    private int computeTaskGrain(int totalRays, int minGrain) {
        int p = pool == null ? 1 : pool.getParallelism();
        int targetTasks = Math.max(1, p << 2);
        int batch = (totalRays + targetTasks - 1) / targetTasks;
        batch = ceilPow2(batch);
        if (batch < minGrain) batch = minGrain;
        if (batch > totalRays && totalRays > 0) batch = totalRays;
        return batch;
    }


    void onAllRaysFinished() {

        if (activeWorkerTasks != 0 || collectFinished != 0 || destroyFinished != 0 || failure != null)
            return;
        collectedNs = System.nanoTime();
        U.putIntVolatile(this, OFF_COLLECT_FINISHED, 1);
        resistanceCache.clear();
        if (U.compareAndSwapInt(this, OFF_CONSOLIDATION_STARTED, 0, 1)) {
            ForkJoinPool p = pool;
            if (p != null && !p.isShutdown()) submitWorker(p, this::runConsolidation);
            else runConsolidation();
        }
    }

    void queueChunkLoad(long chunkPos) {
        chunkLoadQueue.offer(chunkPos);
        requestChunkPump();
    }

    private void requestChunkPump() {
        if (destroyFinished != 0 || failure != null || System.nanoTime() >= admissionDeadline) return;
        // ВАЖНО: если адмишн уже выполняется на этом потоке — НЕ перекачиваемся.
        // server.execute() на серверном потоке запускает задачу INLINE, и помпа
        // рекурсивно входит сама в себя (harvest → requeue → pump → harvest...),
        // ломая итератор chunksInFlight под повторным входом. Незавершённую работу
        // подберёт текущий или следующий проход loadMissingChunksUntil.
        if (admissionInProcess) return;
        if (!U.compareAndSwapInt(this, OFF_ADMISSION_PUMP_QUEUED, 0, 1)) return;
        var server = world.getServer();
        server.execute(this::pumpChunkAdmissions);
    }

    /** Гард реентрантности: true, пока loadMissingChunksUntil идёт на текущем потоке. */
    private volatile boolean admissionInProcess;

    private void pumpChunkAdmissions() {
        U.putIntVolatile(this, OFF_ADMISSION_PUMP_QUEUED, 0);
        long deadline = admissionDeadline;
        if (destroyFinished != 0 || failure != null || System.nanoTime() >= deadline) return;
        loadMissingChunksUntil(deadline);
    }

    void trackChunkFuture(long chunkPos, CompletableFuture<LevelChunk> future) {
        chunksInFlight.put(chunkPos, future);
        if (!future.isDone()) future.whenComplete((result, cause) -> requestChunkPump());
    }

    void loadMissingChunksUntil(long deadline) {
        admissionInProcess = true;
        try {
            if (features != null && !fallbackPhase) {
                pumpFeatureReads(deadline);
                features.flush();
                if (notificationTicketsPendingFlush) {
                    BlastChunkUtil.flushChunkTickets(world);
                    notificationTicketsPendingFlush = false;
                }
            }
            else loadMissingChunksUntilInner(deadline);
        } catch (RuntimeException error) {
            fail(error);
        } finally {
            admissionInProcess = false;
        }
    }

    private void acquireTicket(long ck) {
        if (ticketedChunks.addTo(ck, 1) == 0) {
            BlastChunkUtil.addBlastTicket(world, ck);
        }
    }

    private void releaseTicket(long ck) {
        int prev = ticketedChunks.get(ck);
        if (prev <= 0) return;
        if (prev == 1) {
            ticketedChunks.remove(ck);
            BlastChunkUtil.releaseChunkAsync(world, ck);
        } else {
            ticketedChunks.put(ck, prev - 1);
        }
    }


    private void pumpFeatureReads(long deadline) {
        var reads = features.reads;
        for (var it = reads.iterator(); it.hasNext() && System.nanoTime() < deadline;) {
            long key = it.nextLong();
            var chunk = features.ready(key);
            if (chunk == null) continue;
            if (chunk instanceof ProtoChunk && !(chunk instanceof ImposterProtoChunk)
                    && BlastGenerationHooks.atFeatures(chunk)) {
                features3x3Ready.add(key);
                if (BlastGenerationHooks.releaseNoiseCache(world, (ProtoChunk) chunk))
                    benchmarkNoiseDrops++;
                features.keep(key);
                w1Read++;
            } else {
                features3x3Ready.remove(key);
                w0Read++;
            }
            it.remove();
            processChunkLoadRequest(key, chunk);
            features.release(key);
        }
        int limit = Math.min(CraterPressure.constrained() ? 64 : 128, chunksInFlightCap());
        // Slow admission only. Existing reads, writes and saves must still drain.
        if (BlastGenerationHooks.unloadBacklog(world)) limit = Math.min(limit, 16);
        while (collectFinished == 0 && candidates.size() < 2048 && System.nanoTime() < deadline) {
            Long next = chunkLoadQueue.relaxedPoll();
            if (next == null) break;
            candidates.enqueue(next.longValue());
        }
        while (collectFinished == 0 && reads.size() < limit && System.nanoTime() < deadline) {
            if (candidates.isEmpty()) break;
            long key = candidates.dequeueLong();
            if (waitingRoom.get(key) == null || reads.contains(key)) continue;
            if (resistanceCache.get(key) != null) {
                resumeWaitingRays(key);
                continue;
            }
            LevelChunk live = BlastChunkUtil.liveChunkNow(world, key);
            if (live != null) {
                w0Read++;
                features3x3Ready.remove(key);
                processChunkLoadRequest(key, live);
            } else {
                reads.add(key);
                features.acquire(key);
            }
        }
    }

    private void loadMissingChunksUntilInner(long deadline) {
        int inFlightCap = chunksInFlightCap();
        if (CraterPressure.constrained()) inFlightCap = Math.min(32, inFlightCap);
        while (collectFinished == 0 && System.nanoTime() < deadline
                && chunksInFlight.size() + ticketsPendingFlush.size() < inFlightCap) {
            Long ck = chunkLoadQueue.relaxedPoll();
            if (ck == null) break;
            if (waitingRoom.get(ck) == null) continue;
            if (chunksInFlight.containsKey(ck) || ticketsPendingFlush.contains(ck)) continue;
            // Локальный пакет мог попасть в waitingRoom уже после публикации снимка.
            if (collectFinished == 0 && resistanceCache.get(ck) != null) {
                resumeWaitingRays(ck);
                continue;
            }
            if (loadTicketed.add(ck)) acquireTicket(ck);
            ticketsPendingFlush.add(ck);
        }
        if ((!ticketsPendingFlush.isEmpty() || notificationTicketsPendingFlush)
                && System.nanoTime() < deadline) {
            BlastChunkUtil.flushChunkTickets(world);
            notificationTicketsPendingFlush = false;
            int pending = 0;
            for (int i = 0; i < ticketsPendingFlush.size(); i++) {
                long ck = ticketsPendingFlush.getLong(i);
                CompletableFuture<LevelChunk> future = BlastChunkUtil.blastChunkFuture(world, ck);

                if (future != null) trackChunkFuture(ck, future);
                else ticketsPendingFlush.set(pending++, ck);
            }
            ticketsPendingFlush.size(pending);
        }
        harvestLoadedChunks(deadline);
    }

    static int chunksInFlightCap() {
        int configured = com.hbm_m.config.ModClothConfig.get().blastChunksInFlight;
        return configured > 0
                ? configured
                : Math.max(64, Runtime.getRuntime().availableProcessors() * 8);
    }

    private void harvestLoadedChunks(long deadlineNanos) {
        if (chunksInFlight.isEmpty()) return;
        var it = chunksInFlight.long2ObjectEntrySet().fastIterator();
        while (it.hasNext() && System.nanoTime() < deadlineNanos) {
            var entry = it.next();
            CompletableFuture<LevelChunk> future = entry.getValue();
            if (!future.isDone()) continue;
            long ck = entry.getLongKey();
            it.remove();
            LevelChunk chunk = future.join();
            if (chunk != null) chunk = BlastChunkUtil.liveChunkNow(world, ck);
            if (chunk == null) {
                // До обновления DistanceManager старый FULL future может вернуть
                // UNLOADED. Сохраняем тикет и его место в лимите до следующей проверки.
                ticketsPendingFlush.add(ck);
                continue;
            }
            processChunkLoadRequest(ck, chunk);
            // Transfer nearby FULL claims to the moving carve window. Bound the
            // retained strip independently of the radius; never retain empty air
            // behind the closed frontier or a second claim for the same key.
            if (loadTicketed.remove(ck)) {
                if (algorithm != 1 || distanceSq(ck) <= closedDistanceSq || !warmChunks.add(ck)) {
                    releaseTicket(ck);
                } else if (warmChunks.size() > warmLimit) {
                    releaseTicket(warmChunks.removeFirstLong());
                }
            }

            if (destroyFinished != 0 || failure != null || System.nanoTime() >= deadlineNanos) return;
        }
    }

    void releaseChunkTickets() {
        if (features != null) features.close();
        features3x3Ready.clear();
        attempts.clear();
        candidates.clear();
        deferred.clear();
        for (var it = ticketedChunks.keySet().iterator(); it.hasNext(); ) {
            BlastChunkUtil.releaseChunkAsync(world, it.nextLong());
        }
        ticketedChunks.clear();
        loadTicketed.clear();
        warmChunks.clear();
        ticketsPendingFlush.clear();
        notificationTicketsPendingFlush = false;
        chunksInFlight.clear();
    }

    private int chunksLoadedCounter;

    void processChunkLoadRequest(long chunkPos, ChunkAccess chunk) {
        if (chunk == null) return;
        progressOps++;

        if (collectFinished == 0 && waitingRoom.get(chunkPos) != null) {
            if (resistanceCache.get(chunkPos) == null) {
                long start = System.nanoTime();
                var snapshot = ChunkResistanceSnapshot.fromChunk(chunk, subchunkPerChunk);
                sampledChunks[ring(chunkPos)]++;
                for (var section : snapshot.sections) {
                    if (section == null) continue;
                    if (section.nibbles != null) {
                        packedBytes += section.nibbles.length;
                        savedBytes += 2048 - section.nibbles.length;
                    } else if (section.bytes != null) packedBytes += section.bytes.length;
                    else if (section.raw != null) packedBytes += 4L * section.raw.length;
                }
                resistanceCache.put(chunkPos, snapshot);
                snapshotNs += System.nanoTime() - start;
            }
        } else if (mirror != null && chunk instanceof LevelChunk full) {
            mirror.put(chunkPos, full);
        }
        if ((chunksLoadedCounter++ % 500) == 0) {
            Runtime rt = Runtime.getRuntime();
            long usedMB = Math.max(0L, rt.totalMemory() - rt.freeMemory()) >> 20;
            MainRegistry.LOGGER.info(
                    "[NUKE MK5 ENGINE] chunks loaded: {} (tickets={}, inFlight={}, resCache={}, mirror={}, masks={}, heap={}/{} MB)",
                    chunksLoadedCounter,
                    ticketedChunks.size(),
                    chunksInFlight.size(),
                    resistanceCache.size(),
                    mirror != null ? mirror.size() : 0,
                    destructionMap.size(),
                    usedMB,
                    rt.maxMemory() >> 20);
        }

        resumeWaitingRays(chunkPos);
    }

    private final RayHeights outer = Boolean.getBoolean("hbm.mk5Slice") ? new RayHeights() : null;

    private static final class RayHeights {
        int chunks, above160, above200, above256;
        long rays;
        long[] bins;

        void add(java.util.List<int[]> pages, int minY, int height) {
            if (bins == null) bins = new long[height];
            int lowest = Integer.MAX_VALUE;
            for (int[] page : pages) for (int i = 1; i < page.length; i += RAY_STRIDE) {
                int y = page[i] >>> 8;
                bins[y]++;
                lowest = Math.min(lowest, minY + y);
                rays++;
            }
            if (lowest == Integer.MAX_VALUE) return;
            chunks++;
            if (lowest > 160) above160++;
            if (lowest > 200) above200++;
            if (lowest > 256) above256++;
        }

        int quantile(int minY, long rank) {
            for (int i = 0; i < bins.length; i++) if ((rank -= bins[i]) <= 0) return minY + i;
            throw new IllegalStateException("Invalid ray sample");
        }

        String report(int minY) {
            return "chunks=" + chunks + " rays=" + rays + (rays == 0 ? "" : " minY=" + quantile(minY, 1)
                    + " p50Y=" + quantile(minY, (rays + 1) / 2) + " maxY=" + quantile(minY, rays)
                    + " allAbove[160,200,256]=" + above160 + "," + above200 + "," + above256);
        }
    }

    public int outerSamples() { return outer == null ? 0 : outer.chunks; }

    public String sliceReport() {
        RayHeights waiting = new RayHeights();
        long maxSq = 0;
        synchronized (waitingRoom) {
            for (long key : waitingRoom.keySet()) {
                long d = distanceSq(key);
                maxSq = Math.max(maxSq, d);
                if (d > 46 * 46) waiting.add(waitingRoom.get(key), worldMinY, worldHeight);
            }
        }
        return "loads=" + chunksLoadedCounter + " maxWaitingRadius=" + Math.sqrt(maxSq)
                + " " + (features == null ? "W0" : features.diagnostics())
                + " outerWaiting " + waiting.report(worldMinY) + " outerResumed " + outer.report(worldMinY);
    }

    private void resumeWaitingRays(long chunkPos) {
        java.util.ArrayList<int[]> pages;
        synchronized (waitingRoom) {
            pages = waitingRoom.remove(chunkPos);
        }
        if (pages == null) return;
        if (outer != null && distanceSq(chunkPos) > 46 * 46) outer.add(pages, worldMinY, worldHeight);
        ForkJoinPool p = pool;
        if (p == null || p.isShutdown()) {
            if (!cancelling) fail(new IllegalStateException("MK5 worker pool unavailable during ray resume"));
            return;
        }
        // Передаём страницы целиком. Не копируем очередь чанка в гигантский массив.
        submitWorker(p, () -> {
            for (int[] page : pages) {
                if (destroyFinished != 0) return;
                int count = page.length / RAY_STRIDE;
                if (!offerCrossings(p, chunkPos, page, count))
                    new ResumeBatchTask(chunkPos, page, 0, count, computeTaskGrain(count, 4096), null).invoke();
            }
        });
    }

    private boolean offerCrossings(ForkJoinPool executor, long chunk, int[] page, int count) {
        if (algorithm != 1 || !CraterCompute.available(count)) return false;
        double[] input = new double[count * 6];
        for (int i = 0; i < count; i++) {
            int index = page[i * RAY_STRIDE], local = page[i * RAY_STRIDE + 1];
            double dy = 1.0 - (index * invRayIndexScale) * 2.0;
            double r = Math.sqrt(Math.max(0.0, 1.0 - dy * dy));
            double angle = GOLDEN_ANGLE * index;
            crossing(input, i*6, Math.cos(angle)*r, (ChunkPos.getX(chunk)<<4) | (local&15), explosionX);
            crossing(input, i*6+1, dy, worldMinY + (local>>>8), explosionY);
            crossing(input, i*6+2, Math.sin(angle)*r, (ChunkPos.getZ(chunk)<<4) | ((local>>>4)&15), explosionZ);
        }
        var result = CraterCompute.offer(input);
        if (result == null) return false;
        // Hold the frontier until either the GPU or the timeout schedules exactly one continuation.
        U.getAndAddInt(this, OFF_ACTIVE_WORKER_TASKS, 1);
        result.whenComplete((paths, failure) -> {
            try {
                submitWorker(executor, () -> new ResumeBatchTask(chunk, page, 0, count,
                        computeTaskGrain(count, 4096), paths).invoke());
            } finally {
                workerFinished();
            }
        });
        return true;
    }

    private static void crossing(double[] input, int i, double direction, int cell, double origin) {
        if (Math.abs(direction) < RAY_DIRECTION_EPSILON) {
            input[i] = input[i+3] = Double.POSITIVE_INFINITY;
        } else {
            input[i+3] = 1.0 / Math.abs(direction);
            input[i] = (direction > 0 ? cell + 1 - origin : origin - cell) * input[i+3];
        }
    }

    void submitPostLoadWork(ForkJoinPool p, Runnable work, Runnable rejectedCleanup) {
        U.getAndAddInt(this, OFF_PENDING_POST_LOAD_WORK, 1);
        boolean accepted =
                submitWorker(
                        p,
                        () -> {
                            try {
                                work.run();
                            } finally {
                                finishPostLoadWork();
                            }
                        });
        if (!accepted) {
            try {
                rejectedCleanup.run();
            } finally {
                finishPostLoadWork();
            }
        }
    }

    void finishPostLoadWork() {
        U.getAndAddInt(this, OFF_PENDING_POST_LOAD_WORK, -1);
    }

    private void drainBoundaries(long deadline) {
        BlockPos.MutableBlockPos pos = TL_POS.get();
        BlockState air = Blocks.AIR.defaultBlockState();
        while (!boundaries.isEmpty()) {
            BoundaryUpdates work = boundaries.peek();
            LongArrayList positions = work.positions();
            while (!positions.isEmpty()) {
                if (System.nanoTime() >= deadline) return;
                long lp = positions.removeLong(positions.size() - 1);
                pos.set(BlockPos.getX(lp), BlockPos.getY(lp), BlockPos.getZ(lp));
                if (!world.getBlockState(pos).isAir()) continue;
                if (onlyDoomedFluid(pos)) continue;
                world.updateNeighborsAt(pos, air.getBlock());
                air.updateNeighbourShapes(world, pos, Block.UPDATE_CLIENTS);
            }
            boundaries.remove();
            LONG_LIST_POOL.recycle(positions);
            releaseNeighborhoodTickets(work.chunk(), work.tickets());
            releaseTicket(work.chunk());
            activeCarveChunks--;
            progressOps++;
        }
    }


    @Override
    public boolean isComplete() {
        return failure == null && collectFinished != 0 && consolidationFinished != 0 && destroyFinished != 0;
    }

    @Override
    public boolean hasFailed() {
        return failure != null;
    }

    @Override
    public boolean isContained() {
        return isContained;
    }

    Int2ObjectOpenHashMap<BitMask> splitBySubchunk(ConcurrentBitSet chunkMask) {
        Int2ObjectOpenHashMap<BitMask> m = new Int2ObjectOpenHashMap<>();
        try {
            // Closed masks already use the native YZX section layout.
            for (int section = 0; section < subchunkPerChunk; section++) {
                int start = section << 12;
                int first = chunkMask.nextSetBit(start);
                if (first < 0) break;
                section = first >>> 12;
                OffHeapBitSet mask = new OffHeapBitSet(SUB_MASK_SIZE);
                m.put(section, mask);
                mask.loadSection(chunkMask, section);
            }
            return m;
        } catch (RuntimeException | Error cause) {
            freeMasks(m);
            throw cause;
        }
    }

    Int2ObjectOpenHashMap<BitMask> buildMasksFromAgg(
            long cpLong, ChunkAgg agg, LevelChunkSection[] sections) {
        Int2ObjectOpenHashMap<BitMask> sub = new Int2ObjectOpenHashMap<>();
        try {
            Int2DoubleOpenHashMap dmg = agg.damage;
            Int2DoubleOpenHashMap len = agg.passLen;

            if (!dmg.isEmpty()) {
                ObjectIterator<Int2DoubleMap.Entry> it = dmg.int2DoubleEntrySet().fastIterator();
                while (it.hasNext()) {
                    Int2DoubleMap.Entry e = it.next();
                    int bitIndex = e.getIntKey();
                    int yGlobal = worldHeight - 1 - (bitIndex >>> 8);
                    int subY = yGlobal >>> 4;
                    int xLocal = (bitIndex >>> 4) & 0xF;
                    int zLocal = bitIndex & 0xF;
                    int yLocal = yGlobal & 0xF;
                    int localIndex = (yLocal << 8) | (zLocal << 4) | xLocal;
                    if (shouldDestroy(cpLong, bitIndex, sections, e.getDoubleValue(), len.get(bitIndex))) {
                        sub.computeIfAbsent(subY, k -> new OffHeapBitSet(SUB_MASK_SIZE)).set(localIndex);
                    }
                }
            }
            if (!len.isEmpty()) {
                ObjectIterator<Int2DoubleMap.Entry> it = len.int2DoubleEntrySet().fastIterator();
                while (it.hasNext()) {
                    Int2DoubleMap.Entry e = it.next();
                    int bitIndex = e.getIntKey();
                    if (dmg.containsKey(bitIndex)) continue;
                    int yGlobal = worldHeight - 1 - (bitIndex >>> 8);
                    int subY = yGlobal >>> 4;
                    int xLocal = (bitIndex >>> 4) & 0xF;
                    int zLocal = bitIndex & 0xF;
                    int yLocal = yGlobal & 0xF;
                    int localIndex = (yLocal << 8) | (zLocal << 4) | xLocal;
                    if (shouldDestroy(cpLong, bitIndex, sections, 0.0, e.getDoubleValue())) {
                        sub.computeIfAbsent(subY, k -> new OffHeapBitSet(SUB_MASK_SIZE)).set(localIndex);
                    }
                }
            }
            return sub;
        } catch (RuntimeException | Error cause) {
            freeMasks(sub);
            throw cause;
        }
    }

    private static void freeMasks(Int2ObjectOpenHashMap<BitMask> masks) {
        for (BitMask mask : masks.values()) mask.free();
        masks.clear();
    }

    boolean shouldDestroy(
            long cpLong, int bitIndex, LevelChunkSection[] sections, double accumulatedDamage, double passLen) {
        int yGlobal = worldHeight - 1 - (bitIndex >>> 8);
        int subY = yGlobal >>> 4;
        if (subY < 0 || subY >= sections.length) return false;
        LevelChunkSection s = sections[subY];
        if (s.hasOnlyAir()) return false;
        int xLocal = (bitIndex >>> 4) & 0xF;
        int zLocal = bitIndex & 0xF;
        int yLocal = yGlobal & 0xF;
        BlockState st = s.getBlockState(xLocal, yLocal, zLocal);
        if (st.isAir()) return false;
        float resistance = getNukeResistance(st);
        if (accumulatedDamage >= (resistance * DAMAGE_THRESHOLD_MULT)) return true;
        return resistance <= LOW_R_BOUND && passLen >= LOW_R_PASS_LENGTH_BREAK;
    }

    @Override
    public void setDetonator(UUID detonator) {
        this.detonator = detonator;
    }

    @Override
    public void update(long msBudget) {
        if (destroyFinished != 0 || failure != null) return;
        captureStage(startedNs == 0 ? "start" : "progress");
        if (startedNs == 0) startedNs = System.nanoTime();
        long deadline = System.nanoTime() + Math.min(msBudget, 4L) * 1_000_000L;
        admissionDeadline = deadline;
        drainBoundaries(deadline);
        int admittedVersion;
        do {
            try {
                pumpCarveWindow(deadline);
            } catch (RuntimeException error) {
                fail(error);
                return;
            }
            if (destroyFinished != 0 || failure != null) return;
            if (sectionUpdates != null) sectionUpdates.drain(deadline);
            if (destroyFinished != 0 || failure != null) return;
            loadMissingChunksUntil(deadline);
            if (destroyFinished != 0 || failure != null) return;
            admittedVersion = notificationAdmissionVersion;
            if (sectionUpdates != null) sectionUpdates.drain(deadline);
        } while (notificationAdmissionVersion != admittedVersion && System.nanoTime() < deadline);
        logProgress();
        maybeFinish();
    }

    private long nextProgressLogNanos = System.nanoTime();

    /**
     * Stall-watchdog: счётчик реального прогресса (загрузка чанка, публикация
     * вырезки, подача carve-работы). После смерти световых/чанковых mailbox-потоков
     * (например, OOM внутри ванильного light engine) futures не завершаются вечно —
     * без этого детекта движок тикал бесконечно, держал тикеты/пул/зеркало и
     * «душил» сервер. 60 секунд без единицы прогресса = abort через fail().
     */
    private volatile long progressOps;
    private long watchdogSignature = Long.MIN_VALUE;
    private long lastProgressNanos = System.nanoTime();

    /** Рабочие потоки и загрузка чанков не масштабируются со скоростью тиков. */
    private void logProgress() {
        long now = System.nanoTime();
        if (now - nextProgressLogNanos < 0) return;
        nextProgressLogNanos = now + 5_000_000_000L;
        long signature = progressOps * 31L
                + pendingRays * 7L
                + activeWorkerTasks * 11L
                + collectFinished * 3L
                + consolidationStarted * 5L
                + consolidationFinished * 13L
                + destroyFinished * 17L
                + chunksInFlight.size() * 19L
                + waitingRoom.size() * 23L
                + pendingPostLoadWork * 29L
                + ticketsPendingFlush.size() * 31L
                + activeCarveChunks * 37L
                + ((sectionUpdates != null && sectionUpdates.hasPending()) ? 101L : 0L);
        if (signature != watchdogSignature) {
            watchdogSignature = signature;
            lastProgressNanos = now;
        }

        if (now - lastProgressNanos >= 60_000_000_000L) {
            captureStage("watchdog");
            fail(new java.util.concurrent.TimeoutException(
                    "MK5 engine stalled for 60s without progress (progressOps=" + progressOps
                            + ", chunksInFlight=" + chunksInFlight.size()
                            + ", awaitingHolderOrFull=" + ticketsPendingFlush.size()
                            + ", loadQueued=" + !chunkLoadQueue.isEmpty()
                            + ", waitingChunks=" + waitingRoom.size()
                            + ", tickets=" + ticketedChunks.size()
                            + ", carvePending=" + (sectionUpdates != null && sectionUpdates.hasPending())
                            + ") — aborting to keep the server alive"));
            return;
        }

        int stuckQueue = chunkLoadQueue.isEmpty() ? 0 : 1;
        boolean wedged = pendingRays > 0
                && activeWorkerTasks == 0
                && waitingRoom.isEmpty()
                && pendingPostLoadWork == 0
                && chunksInFlight.isEmpty()
                && ticketsPendingFlush.isEmpty()
                && stuckQueue == 0;
        Runtime rt = Runtime.getRuntime();
        long usedMB = Math.max(0L, rt.totalMemory() - rt.freeMemory()) >> 20;
        long[] cKeys = carveKeys;
        int carveRem = cKeys != null ? Math.max(0, cKeys.length - carveCursor) : 0;
        MainRegistry.LOGGER.info(
                "[NUKE MK5 ENGINE] pendingRays={}, workers={}, collect={}, consolidate={}, destroy={}, tickets={}, inFlight={}, awaitingHolderOrFull={}, loadQueued={}, resCache={}, mirror={}, waitingChunks={}, postLoad={}, masks={}, aggs={}, carveActive={}, carveRem={}, heap={}/{} MB{}",
                pendingRays, activeWorkerTasks, collectFinished, consolidationFinished, destroyFinished,
                ticketedChunks.size(), chunksInFlight.size(), ticketsPendingFlush.size(), stuckQueue != 0, resistanceCache.size(),
                mirror != null ? mirror.size() : 0,
                waitingRoom.size(), pendingPostLoadWork,
                destructionMap.size(), aggMap.size(),
                activeCarveChunks, carveRem,
                usedMB, rt.maxMemory() >> 20,
                wedged ? " | WEDGED: rays lost — no pending work but rays incomplete" : "");
    }

    @Override
    public void cancel() {
        captureStage(failure != null ? "failed" : isComplete() ? "complete" : "cancelled");
        cancelling = true;
        U.putIntVolatile(this, OFF_COLLECT_FINISHED, 1);
        U.putIntVolatile(this, OFF_CONSOLIDATION_FINISHED, 1);
        U.putIntVolatile(this, OFF_DESTROY_FINISHED, 1);
        if (sectionUpdates != null) sectionUpdates.close();
        if (!mainCleanupDone) {
            mainCleanupDone = true;
            try {
                if (!BlastChunkUtil.serverShuttingDown(world)) drainBoundaries(Long.MAX_VALUE);
                boundaries.clear();
        publishingMasks.clear();
            } finally {
                releasePoolIfHeld();
                if (U.getAndSetInt(this, OFF_MAP_ACQUIRED, 0) != 0) BlastChunkUtil.releaseMirrorMap(world);
                releaseChunkTickets();
                if (activeWorkerTasks == 0) finishCancellation();
            }
        }
        if (activeWorkerTasks == 0) finishCancellation();
    }

    private void finishCancellation() {
        if (!U.compareAndSwapInt(this, OFF_WORKER_CLEANUP, 0, 1)) return;
        if (waitingRoom != null) waitingRoom.clear();

        carveKeys = null;
        if (resistanceCache != null) resistanceCache.clear();
        if (destructionMap != null) destructionMap.clear();
        if (aggMap != null) aggMap.clear();
        if (chunkLoadQueue != null) chunkLoadQueue.clear();
    }

    @Override
    public void cancelJob() {
        var server = world.getServer();
        if (server.isSameThread()) cancel();
        else server.execute(this::cancel);
    }

    void runConsolidation() {
        MainRegistry.LOGGER.info(
                "[NUKE MK5 ENGINE] consolidation: masks={}, aggs={}", destructionMap.size(), aggMap.size());
        U.putIntVolatile(this, OFF_CONSOLIDATION_FINISHED, 1);
    }

    private long distanceSq(long key) {
        long dx = ChunkPos.getX(key) - (originX >> 4);
        long dz = ChunkPos.getZ(key) - (originZ >> 4);
        return dx * dx + dz * dz;
    }

    // Only the server starts ray batches. With no active workers, every unfinished
    // direction is parked in waitingRoom. A straight DDA ray cannot decrease either
    // absolute chunk offset. Leave two chunks for boundary notifications.
    private void advanceFrontier() {
        if (finalWindow || (carveKeys != null && carveCursor < carveKeys.length)) return;
        long[] keys;
        if (consolidationFinished != 0) {
            keys = (algorithm == 2) ? aggMap.keySetLong() : destructionMap.keySetLong();
            finalWindow = true;
        } else {
            long now = System.nanoTime();
            if (algorithm != 1 || now - nextFrontierCheck < 0 || pendingRays <= 0
                    || activeWorkerTasks != 0 || waitingRoom.isEmpty()) return;
            nextFrontierCheck = now + 50_000_000L;
            long nearest = Long.MAX_VALUE;
            for (long key : waitingRoom.keySet()) nearest = Math.min(nearest, distanceSq(key));
            if (nearest == Long.MAX_VALUE || nearest <= 4) return;
            double radius = Math.sqrt(nearest) - 1.5;
            long limit = (long) (radius * radius);
            if (limit <= closedDistanceSq) return;
            closedDistanceSq = limit;
            LongArrayList batch = new LongArrayList();
            for (long key : destructionMap.keySet()) {
                if (distanceSq(key) <= closedDistanceSq && !deferred.contains(key)) batch.add(key);
            }
            for (long key : resistanceCache.keySet()) {
                if (distanceSq(key) > closedDistanceSq) continue;
                resistanceCache.remove(key);
                if (!destructionMap.containsKey(key)) {
                    if (features != null) features.cool(key);
                    if (warmChunks.remove(key)) releaseTicket(key);
                }
            }
            keys = batch.toLongArray();
        }
        // Keep 8x8 tiles together so adjacent publications share their 3x3 tickets.
        LongArrays.quickSort(keys, (a, b) -> {
            int dx = Integer.compare(ChunkPos.getX(a) >> 3, ChunkPos.getX(b) >> 3);
            if (dx != 0) return dx;
            int dz = Integer.compare(ChunkPos.getZ(a) >> 3, ChunkPos.getZ(b) >> 3);
            return dz != 0 ? dz : Long.compare(a, b);
        });
        carveKeys = keys;
        carveCursor = 0;
    }

    /**
     * Скользящее окно вырезания (32–64 чанка одновременно):
     * извлекает запись из destructionMap/aggMap, вешает carve-тикет, передаёт на
     * carve; по завершении публикации тикет и 3×3 тикеты соседей сразу снимаются.
     */
    private void pumpCarveWindow(long deadlineNanos) {
        if (destroyFinished != 0 || failure != null) return;
        if (features != null && !fallbackPhase) {
            pumpFeatureWrites(deadlineNanos);
            features.flush();
            if (!fallbackPhase) return;
        } else advanceFrontier();
        long[] keys = carveKeys;
        if (keys == null || carveCursor >= keys.length) return;
        int windowCap = Math.min(64, Math.max(16, chunksInFlightCap() / 2));
        ForkJoinPool p = pool;
        boolean poolActive = (p != null && !p.isShutdown());
        if (!poolActive) return;

        while (carveCursor < keys.length && activeCarveChunks < windowCap && System.nanoTime() < deadlineNanos) {
            // Leave room for the 64 already admitted W0 publications. Never block the server thread.
            if (CraterLodUpdates.backlogged()) break;
            submitFullCarve(keys[carveCursor++], p);
        }
    }

    private void submitFullCarve(long cpLong, ForkJoinPool p) {
        if (algorithm == 2) {
            ChunkAgg agg = aggMap.remove(cpLong);
            if (agg == null) return;
            activeCarveChunks++;
            acquireTicket(cpLong);
            submitPostLoadWork(
                    p,
                    () -> {
                        agg.drainUnlocked();
                        applyAggregate(cpLong, agg);
                    },
                    agg::clear);
        } else {
            ConcurrentBitSet bits = destructionMap.remove(cpLong);
            if (bits == null || bits.isEmpty()) return;
            if (features != null) publishingMasks.put(cpLong, bits);
            activeCarveChunks++;
            if (!warmChunks.remove(cpLong)) acquireTicket(cpLong);
            submitPostLoadWork(
                    p,
                    () -> {
                        Int2ObjectOpenHashMap<BitMask> masks = splitBySubchunk(bits);
                        if (masks.isEmpty()) {
                            world.getServer().execute(() -> {
                                publishingMasks.remove(cpLong);
                                releaseTicket(cpLong);
                                if (activeCarveChunks > 0) activeCarveChunks--;
                            });
                            return;
                        }
                        boolean transferred = false;
                        try {
                            applyCarve(cpLong, masks);
                            transferred = true;
                        } finally {
                            if (!transferred) freeMasks(masks);
                        }
                    },
                    () -> {});
        }
    }

    // FULL notifications promote a 3x3 area, and LIGHT can touch its outer ring.
    // Release the centre once that whole 5x5 is behind the ray frontier and no
    // potential W1 edit remains there. Never chase the advancing FEATURES edge.
    private long nextInteriorCheck;
    private int earlyFull;

    private void carveClosedInterior(long deadline) {
        if (algorithm != 1 || finalWindow || deferred.isEmpty() || closedDistanceSq < 8
                || activeCarveChunks >= 16 || pool == null || pool.isShutdown()
                || System.nanoTime() < nextInteriorCheck || CraterLodUpdates.backlogged()) return;
        if (System.nanoTime() >= deadline) return;
        nextInteriorCheck = System.nanoTime() + 100_000_000L;
        long[] keys = deferred.toLongArray();
        LongArrays.quickSort(keys, (a, b) -> Long.compare(distanceSq(a), distanceSq(b)));
        candidate: for (long key : keys) {
            if (activeCarveChunks >= 16 || System.nanoTime() >= deadline) break;
            int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    long neighbor = ChunkPos.asLong(x + dx, z + dz);
                    if (distanceSq(neighbor) > closedDistanceSq
                            || (destructionMap.containsKey(neighbor) && !deferred.contains(neighbor))) continue candidate;
                }
            }
            deferred.remove(key);
            submitFullCarve(key, pool);
            earlyFull++;
        }
    }

    private void defer(long key, Rejection reason) {
        if (deferred.add(key)) rejections[reason.ordinal()]++;
        features.cool(key);
    }

    private void pumpFeatureWrites(long deadline) {
        carveClosedInterior(deadline);
        var writes = features.writes;
        for (var it = writes.iterator(); it.hasNext() && System.nanoTime() < deadline;) {
            if (CraterLodUpdates.backlogged()) break;
            long key = it.nextLong();
            var chunk = features.ready(key);
            if (chunk == null) continue;
            var reason = W1ProtoCarver.rejection(world, chunk);
            if (reason == null && !tryFeatureCarve(key, (ProtoChunk) chunk)) {
                reason = W1ProtoCarver.rejection(world, chunk);
                if (reason == null) reason = Rejection.Advanced;
            }
            if (reason != null) {
                if ((reason == Rejection.NeighborLvl || reason == Rejection.NeighborFeat || reason == Rejection.Advanced)
                        && attempts.addTo(key, 1) < 3) {
                    retries++;
                    continue;
                }
                defer(key, reason);
            }
            attempts.remove(key);
            features.cool(key);
            features.release(key);
            it.remove();
            progressOps++;
        }
        advanceFrontier();
        if (carveKeys == null) return;
        while (carveCursor < carveKeys.length && writes.size() < 64 && System.nanoTime() < deadline) {
            long key = carveKeys[carveCursor++];
            if (deferred.contains(key) || writes.contains(key)) continue;
            // A previous window may have published this key after the current snapshot was taken.
            if (algorithm == 2 ? !aggMap.containsKey(key) : !destructionMap.containsKey(key)) continue;
            if (BlastChunkUtil.liveChunkNow(world, key) != null) defer(key, Rejection.Live);
            else if (!features3x3Ready.contains(key)) defer(key, Rejection.No3x3);
            else {
                writes.add(key);
                features.acquire(key);
            }
        }
        if (!finalWindow || carveCursor < carveKeys.length || !writes.isEmpty() || !features.reads.isEmpty()) return;
        features.coolAll();
        fallbackNs = System.nanoTime();
        fallbackPhase = true;
        carveKeys = deferred.toLongArray();
        LongArrays.quickSort(carveKeys);
        carveCursor = 0;
    }

    private boolean tryFeatureCarve(long key, ProtoChunk proto) {
        java.util.BitSet mask;
        if (algorithm == 2) {
            var agg = aggMap.get(key);
            agg.drainUnlocked();
            var split = buildMasksFromAgg(key, agg, proto.getSections());
            mask = new java.util.BitSet();
            try {
                for (var entry : split.int2ObjectEntrySet()) {
                    BitMask bits = entry.getValue();
                    for (int i = bits.nextSetBit(0); i >= 0 && i < 4096; i = bits.nextSetBit(i + 1))
                        mask.set((entry.getIntKey() << 12) + i);
                }
            } finally {
                freeMasks(split);
            }
        } else {
            mask = java.util.BitSet.valueOf(destructionMap.get(key).toLongArray());
        }
        BlockPos candidate = null;
        if (diskMarker == null && distanceSq(key) * 256L > (long)radius * radius / 4) {
            for (int i = mask.length() - 1; i >= 0; i = mask.previousSetBit(i - 1)) {
                int x = i & 15, z = (i >>> 4) & 15, y = worldMinY + (i >>> 8);
                if (x < 3 || x > 12 || z < 3 || z > 12 || y <= world.getSeaLevel() + 2) continue;
                if (proto.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) != y) continue;
                candidate = new BlockPos((ChunkPos.getX(key) << 4) + x, y, (ChunkPos.getZ(key) << 4) + z);
                break;
            }
        }
        if (geometry != null) geometry.blocks("beforeW1", key, proto.getSections(), mask::get);
        if (!W1ProtoCarver.carve(world, proto, mask, it.unimi.dsi.fastutil.ints.Int2ObjectMaps.emptyMap())) return false;
        if (geometry != null) geometry.blocks("afterW1", key, proto.getSections(), null);
        if (candidate != null) diskMarker = candidate;
        if (algorithm == 2) aggMap.remove(key).clear();
        else destructionMap.remove(key);
        if (firstCarveNs == 0) firstCarveNs = System.nanoTime();
        w1Carved++;
        recordBenchmarkChunk(key, 1);
        CraterLodUpdates.schedule(world, proto);
        return true;
    }

    void maybeFinish() {
        if (features != null && !fallbackPhase) return;
        boolean doneCollect = (collectFinished != 0);
        boolean doneConsolidate = (consolidationFinished != 0);
        boolean doneDestroy = (destroyFinished != 0);
        if (!doneCollect || !doneConsolidate || doneDestroy || !finalWindow) return;
        long[] keys = carveKeys;
        if (keys != null && carveCursor < keys.length) return;
        if (activeCarveChunks > 0) return;
        if (sectionUpdates != null && sectionUpdates.hasPending()) return;
        if (pendingPostLoadWork != 0) return;
        if (!waitingRoom.isEmpty()) return;
        if (!U.compareAndSwapInt(this, OFF_FINISH_QUEUED, 0, 1)) return;
        world.getServer()
                .execute(
                        () -> {
                            if (destroyFinished != 0 || failure != null) return;
                            long end = System.nanoTime();
                            if (features != null) {
                                StringBuilder counts = new StringBuilder();
                                for (var reason : Rejection.values())
                                    counts.append(" rej").append(reason).append('=').append(rejections[reason.ordinal()]);
                                MainRegistry.LOGGER.info("[MK5-W1] peakClaims={} warmHits={} evictions={} retries={}{}",
                                        features.peakClaims, features.warmHits, features.evictions, retries, counts);
                            }
                            MainRegistry.LOGGER.info("[MK5-W1] enabled={} w1Read={} w0Read={} w1Carved={} w0Carved={} w0Deferred={} raysMs={} firstW1Ms={} fallbackMs={} totalMs={} marker={}",
                                    features != null, w1Read, features == null ? chunksLoadedCounter : w0Read,
                                    w1Carved, w0Carved, deferred.size(), (collectedNs - startedNs) / 1000000,
                                    firstCarveNs == 0 ? -1 : (firstCarveNs - startedNs) / 1000000,
                                    fallbackNs == 0 ? 0 : (end - fallbackNs) / 1000000, (end - startedNs) / 1000000, diskMarker);
                            MainRegistry.LOGGER.info("[MK5-FLUID] suppressedWater={} suppressedLava={} publishing={} earlyFull={}", skippedWater, skippedLava, publishingMasks.size(), earlyFull);
                            MainRegistry.LOGGER.info("[MK5-W2] compact={} snapshotMs={} indexBytes={} savedBytes={} rings=16/32/46/50/56/rest reads={} contacts={}",
                                    W2, snapshotNs / 1_000_000, packedBytes, savedBytes, Arrays.toString(sampledChunks), contacts);
                            MainRegistry.LOGGER.info("[NUKE MK5 ENGINE] published={} loads={}", publishedCount, chunksLoadedCounter);
                            U.putIntVolatile(this, OFF_DESTROY_FINISHED, 1);
                            if (geometry != null) geometry.finish();
                            if (sectionUpdates != null) sectionUpdates.close();
                            releasePoolIfHeld();
                            if (U.getAndSetInt(this, OFF_MAP_ACQUIRED, 0) != 0) {
                                BlastChunkUtil.releaseMirrorMap(world);
                            }

                            releaseChunkTickets();
                        });
    }

    void applyCarve(long chunkPos, Int2ObjectOpenHashMap<BitMask> masks) {
        if (masks.isEmpty()) return;
        progressOps++;
        sectionUpdates.submit(new NukeCarveWork(chunkPos, masks));
    }

    void applyAggregate(long chunkPos, ChunkAgg aggregate) {
        progressOps++;
        sectionUpdates.submit(new NukeCarveWork(chunkPos, aggregate));
    }

    private final class NukeCarveWork extends BulkSectionUpdates.Work {
        private final long chunkPos;
        private final ChunkAgg aggregate;
        private Int2ObjectOpenHashMap<BitMask> masks;
        private final long observed;
        private final Long2ObjectOpenHashMap<BlockState> modified = LONG2OBJECT_POOL.borrow();
        private LongArrayList neighbors = LONG_LIST_POOL.borrow();
        private long selfMask;
        private final int[] highestRemoved = new int[256];
        private LongArrayList lightChanges = new LongArrayList();
        /** 9-битная маска 3×3 соседей, для которых этот carve-юнит взял BLAST_LOAD тикет. */
        private int neighborTicketMask;

        NukeCarveWork(long chunkPos, Int2ObjectOpenHashMap<BitMask> masks) {
            super(chunkPos);
            this.chunkPos = chunkPos;
            this.aggregate = null;
            this.masks = masks;
            long observed = 0;
            for (var iterator = masks.keySet().iterator(); iterator.hasNext(); )
                observed |= 1L << iterator.nextInt();
            this.observed = observed;
        }

        NukeCarveWork(long chunkPos, ChunkAgg aggregate) {
            super(chunkPos);
            this.chunkPos = chunkPos;
            this.aggregate = aggregate;
            long observed = 0;
            for (var iterator = aggregate.damage.keySet().iterator(); iterator.hasNext(); ) {
                observed |= 1L << ((worldHeight - 1 - (iterator.nextInt() >>> 8)) >>> 4);
            }
            for (var iterator = aggregate.passLen.keySet().iterator(); iterator.hasNext(); ) {
                observed |= 1L << ((worldHeight - 1 - (iterator.nextInt() >>> 8)) >>> 4);
            }
            this.observed = observed;
        }

        @Override
        protected long observedSections() {
            return observed;
        }

        @Override
        protected void calculate(SectionSnapshot snapshot) {
            if (aggregate != null) masks = buildMasksFromAgg(chunkPos, aggregate, snapshot.sections);
            if (geometry != null) geometry.blocks("beforeW0", chunkPos, snapshot.sections, index -> {
                var bits = masks.get(index >>> 12);
                return bits != null && bits.get(index & 4095);
            });
            int cx = ChunkPos.getX(chunkPos);
            int cz = ChunkPos.getZ(chunkPos);
            Arrays.fill(highestRemoved, Integer.MIN_VALUE);
            for (var iterator = masks.int2ObjectEntrySet().fastIterator(); iterator.hasNext(); ) {
                var entry = iterator.next();
                int subY = entry.getIntKey();
                int before = modified.size();
                boolean carved =
                        BlastChunkUtil.carveSnapshot(world, cx, cz, subY, snapshot, entry.getValue(), neighbors,
                                modified, highestRemoved, lightChanges);
                if (carved || modified.size() != before || snapshot.sections[subY].hasOnlyAir())
                    selfMask |= 1L << subY;
            }
        }

        @Override
        protected void published(LevelChunk chunk) {
            publishingMasks.remove(chunkPos);
            if (geometry != null) geometry.blocks("afterW0", chunkPos, chunk.getSections(), null);
            w0Carved++;
            if (distanceSq(chunkPos) == 0) {
                MainRegistry.LOGGER.info("[MK5-CENTER] publishedMs={} pendingRays={} earlyFull={} fallback={}",
                        (System.nanoTime() - startedNs) / 1_000_000, pendingRays, earlyFull, fallbackPhase);
            }
            recordBenchmarkChunk(chunkPos, 0);
            try {
                if (selfMask != 0) {
                    chunkFixup(chunkPos, modified, selfMask, highestRemoved, lightChanges);
                    lightChanges = null; // the light worker may still be reading this list
                }
                if (!neighbors.isEmpty()) {
                    boundaries.add(new BoundaryUpdates(chunkPos, neighborTicketMask, neighbors));
                    neighbors = null;
                }
            } finally {
                if (neighbors != null) {
                    releaseNeighborhoodTickets(chunkPos, neighborTicketMask);
                    releaseTicket(chunkPos);
                    if (activeCarveChunks > 0) activeCarveChunks--;
                }
                neighborTicketMask = 0;
            }
        }

        @Override
        protected boolean readyToPublish(LevelChunk chunk) {
            if (selfMask == 0) return true;
            int updatedMask = notificationNeighborhoodReady(chunkPos, neighborTicketMask);
            boolean ready = (updatedMask & (1 << 16)) != 0;
            neighborTicketMask = updatedMask & 0x1FF;
            return ready;
        }


        @Override
        protected void clearAttempt() {
            modified.clear();
            if (neighbors != null) neighbors.clear();
            selfMask = 0;
            if (lightChanges != null) lightChanges.clear();
            if (aggregate != null && masks != null) {
                freeMasks(masks);
                masks = null;
            }
        }

        @Override
        protected void discard() {
            clearAttempt();
            if (aggregate != null) aggregate.clear();
            else if (masks != null) {
                freeMasks(masks);
                masks = null;
            }
            LONG2OBJECT_POOL.recycle(modified);
            if (neighbors != null) LONG_LIST_POOL.recycle(neighbors);
        }
    }

    /**
     * Проверяет 3×3 окрестность чанка перед публикацией. Возвращает обновлённую 9-битную
     * маску взятых тикетов в младших битах + флаг готовности в бите 16.
     */
    int notificationNeighborhoodReady(long chunkPos, int heldMask) {
        int cx = ChunkPos.getX(chunkPos);
        int cz = ChunkPos.getZ(chunkPos);
        boolean ready = true;
        int bit = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++, bit++) {
                if (!isValidChunk(cx + dx, cz + dz)) continue;
                long neighbor = ChunkPos.asLong(cx + dx, cz + dz);
                // Hold the claim across DistanceManager ticks, including while
                // the holder is absent. No load/release/reload cycle per neighbor.
                if (BlastChunkUtil.liveChunkNow(world, neighbor) == null) ready = false;
                if ((heldMask & (1 << bit)) == 0) {
                    heldMask |= (1 << bit);
                    boolean fresh = !ticketedChunks.containsKey(neighbor);
                    acquireTicket(neighbor);
                    if (fresh) {
                        notificationTicketsPendingFlush = true;
                        notificationAdmissionVersion++;
                    }
                }
            }
        }
        return (ready && !notificationTicketsPendingFlush) ? (heldMask | (1 << 16)) : heldMask;
    }

    private void releaseNeighborhoodTickets(long chunkPos, int heldMask) {
        if (heldMask == 0) return;
        int cx = ChunkPos.getX(chunkPos);
        int cz = ChunkPos.getZ(chunkPos);
        int bit = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++, bit++) {
                if ((heldMask & (1 << bit)) != 0) {
                    releaseTicket(ChunkPos.asLong(cx + dx, cz + dz));
                }
            }
        }
    }

    private static boolean isValidChunk(int cx, int cz) {
        return cx >= -1875000 && cx <= 1875000 && cz >= -1875000 && cz <= 1875000;
    }

    void chunkFixup(
            long cpLong,
            Long2ObjectOpenHashMap<BlockState> modified,
            long selfMask,
            int[] highestRemoved, LongArrayList lightChanges) {
        BlockPos.MutableBlockPos p = TL_POS.get();
        BlockState air = Blocks.AIR.defaultBlockState();
        LevelChunk selfChunk = world.getChunkSource().getChunkNow(ChunkPos.getX(cpLong), ChunkPos.getZ(cpLong));
        if (selfChunk != null) {
            // Empty sections omit per-block work. Rebuild the sky columns after
            // all replacements below, before publishing the light task.
            LevelChunkSection[] selfSections = selfChunk.getSections();
            for (int i = 0; i < highestRemoved.length; i++) {
                if (highestRemoved[i] == Integer.MIN_VALUE) continue;
                p.set((ChunkPos.getX(cpLong) << 4) | (i & 15), highestRemoved[i],
                        (ChunkPos.getZ(cpLong) << 4) | (i >>> 4));
                BlastChunkUtil.postCarveBlockUpdate(world, selfChunk, p, Blocks.STONE.defaultBlockState(), air);
            }
            ObjectIterator<Long2ObjectMap.Entry<BlockState>> modIter =
                    modified.long2ObjectEntrySet().fastIterator();
            while (modIter.hasNext()) {
                Long2ObjectMap.Entry<BlockState> entry = modIter.next();
                long lp = entry.getLongKey();
                int x = BlockPos.getX(lp);
                int y = BlockPos.getY(lp);
                int z = BlockPos.getZ(lp);
                BlockState oldState = entry.getValue();
                p.set(x, y, z);
                if (oldState.hasBlockEntity()) {
                    BlastChunkUtil.replaceEmptied(world, p, air, Block.UPDATE_CLIENTS | Block.UPDATE_NEIGHBORS);
                } else {
                    if (BlastChunkUtil.postCarveBlockUpdate(world, selfChunk, p, oldState, air)) {
                        int secIdx = (y - worldMinY) >> 4;
                        if (secIdx < 0 || secIdx >= selfSections.length || !selfSections[secIdx].hasOnlyAir()) {
                            lightChanges.add(lp);
                        }
                    }
                }
            }
        }
        if (++publishedCount == 1) {
            MainRegistry.LOGGER.info("[NUKE MK5 ENGINE] first publication, pendingRays={}", pendingRays);
        }
        progressOps++;
        if (selfChunk != null) {
            if (world.dimensionType().hasSkyLight()) {
                selfChunk.initializeLightSources();
                var sources = selfChunk.getSkyLightSources();
                int baseX = ChunkPos.getX(cpLong) << 4, baseZ = ChunkPos.getZ(cpLong) << 4;
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    int source = Math.max(worldMinY, sources.getLowestSourceY(x, z));
                    lightChanges.add(BlockPos.asLong(baseX + x, Math.min(source, worldMinY + worldHeight - 1), baseZ + z));
                }
            }
            var lighting = BlastChunkUtil.updateLight(world, selfChunk, lightChanges, selfMask);
            CraterResendScheduler.schedule(world, selfChunk, lighting);
        }
    }

    void flushDeferredMissing(LocalAgg agg) {
        if (!agg.hasDeferredMissing()) return;
        var map = agg.missingChunks();
        var iterator = map.long2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            long key = entry.getLongKey();
            IntArrayList list = entry.getValue();
            int[] page = list.toIntArray();
            boolean first;
            synchronized (waitingRoom) {
                var pages = waitingRoom.get(key);
                first = pages == null;
                if (first) waitingRoom.put(key, pages = new java.util.ArrayList<>());
                pages.add(page);
            }
            if (first) queueChunkLoad(key);
            list.clear();
            if (list.elements().length <= 4096) INT_LIST_POOL.recycle(list);
        }
        map.clear();
    }


    boolean traceSingle(int dirIndex, LocalAgg agg, long sourceChunk, int[] page, int offset, int[] paths) {
        int crossingsLeft = paths == null ? 0 : 16;
        int path = paths == null ? 0 : paths[offset / RAY_STRIDE];
        double energy = strength * INITIAL_ENERGY_FACTOR;
        double px = explosionX, py = explosionY, pz = explosionZ;
        int x = originX, y = originY, z = originZ;
        double currentRayPosition = 0.0;
        if (page != null) {
            int local = page[offset + 1];
            x = (ChunkPos.getX(sourceChunk) << 4) | (local & 15);
            z = (ChunkPos.getZ(sourceChunk) << 4) | ((local >>> 4) & 15);
            y = worldMinY + (local >>> 8);
            energy = Float.intBitsToFloat(page[offset + 2]);
            currentRayPosition = Float.intBitsToFloat(page[offset + 3]);
        }
        double dirY = 1.0 - (dirIndex * invRayIndexScale) * 2.0;
        double r = Math.sqrt(Math.max(0.0, 1.0 - dirY * dirY));
        double t = GOLDEN_ANGLE * dirIndex;
        double dirX = Math.cos(t) * r;
        double dirZ = Math.sin(t) * r;
        boolean traceBeam = geometry != null && geometry.beam(dirX, dirY, dirZ);
        double absDirX = Math.abs(dirX);
        int stepX = (absDirX < RAY_DIRECTION_EPSILON) ? 0 : (dirX > 0 ? 1 : -1);
        double tDeltaX = (stepX == 0) ? Double.POSITIVE_INFINITY : 1.0 / absDirX;

        double absDirY = Math.abs(dirY);
        int stepY = (absDirY < RAY_DIRECTION_EPSILON) ? 0 : (dirY > 0 ? 1 : -1);
        double tDeltaY = (stepY == 0) ? Double.POSITIVE_INFINITY : 1.0 / absDirY;

        double absDirZ = Math.abs(dirZ);
        int stepZ = (absDirZ < RAY_DIRECTION_EPSILON) ? 0 : (dirZ > 0 ? 1 : -1);
        double tDeltaZ = (stepZ == 0) ? Double.POSITIVE_INFINITY : 1.0 / absDirZ;

        double minDeltaT = Math.min(tDeltaX, Math.min(tDeltaY, tDeltaZ));
        double radiusLimit = radius - PROCESSING_EPSILON;
        boolean useAggDamage = (algorithm == 2);

        double tMaxX =
                (stepX == 0) ? Double.POSITIVE_INFINITY : ((stepX > 0 ? (x + 1 - px) : (px - x)) * tDeltaX);
        double tMaxY =
                (stepY == 0) ? Double.POSITIVE_INFINITY : ((stepY > 0 ? (y + 1 - py) : (py - y)) * tDeltaY);
        double tMaxZ =
                (stepZ == 0) ? Double.POSITIVE_INFINITY : ((stepZ > 0 ? (z + 1 - pz) : (pz - z)) * tDeltaZ);


        long cachedCPLong = 0L;
        ChunkResistanceSnapshot resSnap = null;
        LevelChunkSection[] sections = null;
        int sectionCount = 0;
        int lastCX = Integer.MIN_VALUE, lastCZ = Integer.MIN_VALUE;
        int chunkMinX = 0, chunkMaxX = 0, chunkMinZ = 0, chunkMaxZ = 0;
        long emptySubMask = 0;
        long bitsetCPLong = Long.MIN_VALUE;
        ConcurrentBitSet currentBits = null;
        int loopCount = 0;
        int maxY = worldMinY + worldHeight;
        DecodedSection[] resCache = TL_RES_CACHE.get();
        EmptySubMaskCache emptyCache = TL_EMPTY_CACHE.get();
        prepareRayCaches(resCache, emptyCache);
        LevelChunkSection lastStorage = null;
        DecodedSection decoded = null;

        try {
            if (energy <= 0) return true;
            while (energy > 0) {
                if ((loopCount++ & 0x3FF) == 0) {
                    if (destroyFinished != 0
                            || y < worldMinY
                            || y >= maxY
                            || Thread.currentThread().isInterrupted()) break;
                    if (currentRayPosition >= radiusLimit) break;
                } else {
                    if (currentRayPosition >= radiusLimit) break;
                    if (y < worldMinY || y >= maxY) break;
                }
                int cx = x >> 4;
                int cz = z >> 4;

                if (cx != lastCX || cz != lastCZ) {
                    cachedCPLong = ChunkPos.asLong(cx, cz);
                    resSnap = resistanceCache.get(cachedCPLong);
                    if (resSnap != null) {
                        sections = null;
                        sectionCount = resSnap.sections.length;
                        emptySubMask = resSnap.emptySubMask;
                    } else {
                        sections = features == null ? BlastChunkUtil.getLoadedSections(mirror, cachedCPLong) : null;
                        if (sections == null) {
                            agg.deferMissing(cachedCPLong, dirIndex,
                                    ((y - worldMinY) << 8) | ((z & 15) << 4) | (x & 15),
                                    (float) energy, (float) currentRayPosition);
                            return false;
                        }
                        sectionCount = sections.length;
                        emptySubMask = emptySubMask(emptyCache, sections);
                    }
                    lastCX = cx;
                    lastCZ = cz;
                    chunkMinX = cx << 4;
                    chunkMaxX = chunkMinX + 16;
                    chunkMinZ = cz << 4;
                    chunkMaxZ = chunkMinZ + 16;
                    if (!useAggDamage && bitsetCPLong != cachedCPLong) {
                        currentBits = null;
                        bitsetCPLong = cachedCPLong;
                    }
                }

                int subY = (y - worldMinY) >> 4;
                if (subY < 0 || subY >= sectionCount) break;
                boolean subIsEmpty = ((emptySubMask >>> subY) & 1) != 0;
                if (subIsEmpty) {
                    crossingsLeft = 0;
                    double minYd = (subY << 4) + worldMinY;
                    double maxYd = minYd + 16.0;

                    double tExitAbs = Double.POSITIVE_INFINITY;
                    if (stepX > 0) tExitAbs = Math.min(tExitAbs, (chunkMaxX - px) * tDeltaX);
                    else if (stepX < 0) tExitAbs = Math.min(tExitAbs, (px - chunkMinX) * tDeltaX);
                    if (stepY > 0) tExitAbs = Math.min(tExitAbs, (maxYd - py) * tDeltaY);
                    else if (stepY < 0) tExitAbs = Math.min(tExitAbs, (py - minYd) * tDeltaY);
                    if (stepZ > 0) tExitAbs = Math.min(tExitAbs, (chunkMaxZ - pz) * tDeltaZ);
                    else if (stepZ < 0) tExitAbs = Math.min(tExitAbs, (pz - chunkMinZ) * tDeltaZ);

                    double deltaT = Math.min(tExitAbs, radius) - currentRayPosition;
                    if (deltaT <= PROCESSING_EPSILON) deltaT = minDeltaT;
                    currentRayPosition += deltaT;
                    if (currentRayPosition >= radiusLimit) break;

                    final double bias = 1e-9;
                    x = (int) Math.floor(px + dirX * (currentRayPosition - bias));
                    y = (int) Math.floor(py + dirY * (currentRayPosition - bias));
                    z = (int) Math.floor(pz + dirZ * (currentRayPosition - bias));

                    tMaxX =
                            (stepX == 0)
                                    ? Double.POSITIVE_INFINITY
                                    : ((stepX > 0 ? (x + 1 - px) : (px - x)) * tDeltaX);
                    tMaxY =
                            (stepY == 0)
                                    ? Double.POSITIVE_INFINITY
                                    : ((stepY > 0 ? (y + 1 - py) : (py - y)) * tDeltaY);
                    tMaxZ =
                            (stepZ == 0)
                                    ? Double.POSITIVE_INFINITY
                                    : ((stepZ > 0 ? (z + 1 - pz) : (pz - z)) * tDeltaZ);
                    continue;
                }
                int xLocal = x & 0xF, yLocal = y & 0xF, zLocal = z & 0xF;
                float resistance;
                if (resSnap != null) {
                    SectionRes sr = resSnap.sections[subY];
                    resistance = sr == null ? -1f : sr.resistanceAt(xLocal, yLocal, zLocal);
                } else {
                    LevelChunkSection storage = sections[subY];
                    if (storage != lastStorage) {
                        decoded = resolveDecoded(resCache, storage);
                        lastStorage = storage;
                    }
                    resistance = decoded.resistanceAt(xLocal, yLocal, zLocal);
                }

                double tExitVoxel = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
                double segLen = tExitVoxel - currentRayPosition;
                double remaining = radius - currentRayPosition;
                if (remaining <= PROCESSING_EPSILON) break;
                boolean clipAtRadius = segLen > remaining - 1e-12;
                if (clipAtRadius) segLen = remaining;

                if (resistance >= 0 && segLen > PROCESSING_EPSILON) {
                    if (resSnap != null && !resSnap.touched && ChunkResistanceSnapshot.TOUCHED.compareAndSet(resSnap, false, true))
                        contacts.incrementAndGet(ring(cachedCPLong));
                    double before = energy;
                    if (resistance >= NUKE_RESISTANCE_CUTOFF) {
                        energy = 0;
                    } else {
                        double distFrac =
                                Math.max(currentRayPosition, MIN_EFFECTIVE_DIST_FOR_ENERGY_CALC) * invRadius;
                        double energyLoss = getEnergyLossFactor(resistance, distFrac) * segLen;
                        energy -= energyLoss;

                        if (useAggDamage) {
                            int bitIndex =
                                    ((worldHeight - 1 - (y - worldMinY)) << 8) | ((x & 0xF) << 4) | (z & 0xF);
                            double damageInc =
                                    Math.max(DAMAGE_PER_BLOCK * segLen, energyLoss) * INITIAL_ENERGY_FACTOR;
                            agg.recordHit(cachedCPLong, bitIndex, damageInc, segLen);
                        } else if (energy > 0) {

                            int bitIndex =
                                    ((y - worldMinY) << 8) | ((z & 15) << 4) | (x & 15);
                            if (currentBits == null) currentBits = getOrCreateDestructionBitSet(cachedCPLong);
                            currentBits.set(bitIndex);
                        }
                    }
                    if (traceBeam) geometry.step(dirIndex, x, y, z, currentRayPosition, resistance, before, energy);
                }

                currentRayPosition = tExitVoxel;
                if (energy <= 0.0 || clipAtRadius) break;
                if (crossingsLeft > 0) {
                    int axis = path & 3;
                    path >>>= 2;
                    crossingsLeft--;
                    if (axis == 0) { x += stepX; tMaxX += tDeltaX; }
                    else if (axis == 1) { y += stepY; tMaxY += tDeltaY; }
                    else { z += stepZ; tMaxZ += tDeltaZ; }
                } else if (tMaxX < tMaxY) {
                    if (tMaxX < tMaxZ) {
                        x += stepX;
                        tMaxX += tDeltaX;
                    } else {
                        z += stepZ;
                        tMaxZ += tDeltaZ;
                    }
                } else {
                    if (tMaxY < tMaxZ) {
                        y += stepY;
                        tMaxY += tDeltaY;
                    } else {
                        z += stepZ;
                        tMaxZ += tDeltaZ;
                    }
                }
            }
            if (energy > 0) isContained = false;
            return true;
        } catch (Exception e) {
            fail(e);
            return true;
        }
    }

    void mergeLocalAgg(LocalAgg agg) {
        if (algorithm != 2) return;
        ObjectIterator<Long2ObjectMap.Entry<IntDoubleAccumulator>> dIter =
                agg.localDamage.long2ObjectEntrySet().fastIterator();
        while (dIter.hasNext()) {
            Long2ObjectMap.Entry<IntDoubleAccumulator> entry = dIter.next();
            getOrCreateChunkAgg(entry.getLongKey()).merge(entry.getValue(), true);
        }
        ObjectIterator<Long2ObjectMap.Entry<IntDoubleAccumulator>> lIter =
                agg.localLen.long2ObjectEntrySet().fastIterator();
        while (lIter.hasNext()) {
            Long2ObjectMap.Entry<IntDoubleAccumulator> entry = lIter.next();
            getOrCreateChunkAgg(entry.getLongKey()).merge(entry.getValue(), false);
        }
        agg.localDamage.clear();
        agg.localLen.clear();
        agg.clear();
    }

    ChunkAgg getOrCreateChunkAgg(long chunkPos) {
        return aggMap.computeIfAbsent(chunkPos, ignored -> new ChunkAgg());
    }

    ConcurrentBitSet getOrCreateDestructionBitSet(long chunkPos) {
        ConcurrentBitSet bits = destructionMap.get(chunkPos);
        if (bits != null) return bits;
        ConcurrentBitSet created = new ConcurrentBitSet(bitsetSize);
        ConcurrentBitSet previous = destructionMap.putIfAbsent(chunkPos, created);
        return previous != null ? previous : created;
    }


    private void prepareRayCaches(DecodedSection[] resistance, EmptySubMaskCache empty) {
        if (empty.epoch == cacheEpoch) return;
        empty.epoch = cacheEpoch;

        Arrays.fill(empty.arrays, null);
        for (DecodedSection decoded : resistance) {
            if (decoded != null) decoded.section = null;
        }
    }

    static final class DecodedSection {
        static final int MAX_LUT = 4096;

        LevelChunkSection section;
        BitStorage storage;
        Palette<BlockState> pal;
        float[] lut;
        boolean single;
        boolean direct;
        float singleRes;
        BlockState singleState;

        static float resistanceOf(BlockState state) {
            if (state.isAir()) return -1f;
            return getNukeResistance(state);
        }

        void decode(LevelChunkSection sec) {
            PalettedContainer<BlockState> container = sec.getStates();
            PalettedContainer.Data<BlockState> data = container.data;
            BitStorage bits = data.storage();
            Palette<BlockState> palette = data.palette();
            if (bits.getBits() == 0 || palette instanceof SingleValuePalette<?>) {
                single = true;
                singleState = palette.valueFor(0);
                singleRes = resistanceOf(singleState);
            } else {
                single = false;
                int palSize = palette.getSize();
                direct = palSize > MAX_LUT;
                if (!direct) {
                    int capacity = Math.max(1 << bits.getBits(), palSize);
                    if (lut == null || lut.length < capacity) lut = new float[Math.max(capacity, 64)];
                    Arrays.fill(lut, 0, capacity, Float.NaN);
                }
                storage = bits;
                pal = palette;
            }
            section = sec;
        }

        float resistanceAt(int xLocal, int yLocal, int zLocal) {
            if (single) return singleRes;
            int pi = storage.get((yLocal << 8) | (zLocal << 4) | xLocal);
            if (direct) return resistanceOf(pal.valueFor(pi));
            float r = lut[pi];
            if (Float.isNaN(r)) {
                r = resistanceOf(pal.valueFor(pi));
                lut[pi] = r;
            }
            return r;
        }
    }


    static final class IntDoubleAccumulator {

        static final int EMPTY = Integer.MIN_VALUE;
        static final int BASE_CAPACITY = 128;
        static final int MAX_RETAINED_CAPACITY = 4096;
        static final double LOAD = 0.50;
        static final int HASH_MUL = 0xC2B2AE35;

        int[] keys;
        double[] vals;
        int mask;
        int shift;
        int size;
        int resizeThreshold;

        IntDoubleAccumulator() {
            this(BASE_CAPACITY);
        }

        IntDoubleAccumulator(int expected) {
            init(capFor(expected));
        }

        void init(int capacity) {
            keys = new int[capacity];
            Arrays.fill(keys, EMPTY);
            vals = new double[capacity];
            mask = capacity - 1;
            shift = 32 - Integer.numberOfTrailingZeros(capacity);
            size = 0;
            resizeThreshold = (int) (capacity * LOAD);
        }

        void clear() {
            if (keys.length > MAX_RETAINED_CAPACITY) {
                init(BASE_CAPACITY);
                return;
            }
            Arrays.fill(keys, EMPTY);
            size = 0;
        }

        void add(int key, double delta) {
            int[] ks = keys;
            double[] vs = vals;
            int m = mask;
            int idx = (key * HASH_MUL) >>> shift;
            while (true) {
                int k = ks[idx];
                if (k == EMPTY) {
                    ks[idx] = key;
                    vs[idx] = delta;
                    if (++size >= resizeThreshold) rehash();
                    return;
                }
                if (k == key) {
                    vs[idx] += delta;
                    return;
                }
                idx = (idx + 1) & m;
            }
        }

        int size() {
            return size;
        }

        void accumulateTo(Int2DoubleOpenHashMap map) {
            int[] ks = keys;
            double[] vs = vals;
            for (int i = 0; i < ks.length; i++) {
                int k = ks[i];
                if (k != EMPTY) map.addTo(k, vs[i]);
            }
        }

        void rehash() {
            int[] oldK = keys;
            double[] oldV = vals;
            int newCap = oldK.length << 1;
            int[] newK = new int[newCap];
            Arrays.fill(newK, EMPTY);
            double[] newV = new double[newCap];
            int newMask = newCap - 1;
            int newShift = 32 - Integer.numberOfTrailingZeros(newCap);
            int newThreshold = (int) (newCap * LOAD);
            int newSize = 0;
            for (int i = 0; i < oldK.length; i++) {
                int k = oldK[i];
                if (k == EMPTY) continue;
                int idx = (k * HASH_MUL) >>> newShift;
                while (newK[idx] != EMPTY) idx = (idx + 1) & newMask;
                newK[idx] = k;
                newV[idx] = oldV[i];
                newSize++;
            }
            keys = newK;
            vals = newV;
            mask = newMask;
            shift = newShift;
            resizeThreshold = newThreshold;
            size = newSize;
        }
    }

    static final class LocalAgg {
        final Long2ObjectOpenHashMap<IntDoubleAccumulator> localDamage = new Long2ObjectOpenHashMap<>(16);
        final Long2ObjectOpenHashMap<IntDoubleAccumulator> localLen = new Long2ObjectOpenHashMap<>(16);
        final Long2ObjectOpenHashMap<IntArrayList> deferredMissing = new Long2ObjectOpenHashMap<>(4);
        long lastCp = Long.MIN_VALUE;
        IntDoubleAccumulator lastDmg;
        IntDoubleAccumulator lastLen;

        void clear() {
            if (!localDamage.isEmpty()) {
                ObjectIterator<Long2ObjectMap.Entry<IntDoubleAccumulator>> it =
                        localDamage.long2ObjectEntrySet().fastIterator();
                while (it.hasNext()) ACC_POOL.recycle(it.next().getValue());
                localDamage.clear();
            }
            if (!localLen.isEmpty()) {
                ObjectIterator<Long2ObjectMap.Entry<IntDoubleAccumulator>> it =
                        localLen.long2ObjectEntrySet().fastIterator();
                while (it.hasNext()) ACC_POOL.recycle(it.next().getValue());
                localLen.clear();
            }
            lastCp = Long.MIN_VALUE;
            lastDmg = null;
            lastLen = null;
            if (!deferredMissing.isEmpty()) {
                for (IntArrayList list : deferredMissing.values()) {
                    list.clear();
                    INT_LIST_POOL.recycle(list);
                }
                deferredMissing.clear();
            }
        }

        void deferMissing(long chunkPos, int dirIndex, int local, float energy, float distance) {
            IntArrayList list = deferredMissing.get(chunkPos);
            if (list == null) {
                list = INT_LIST_POOL.borrow();
                deferredMissing.put(chunkPos, list);
            }
            list.add(dirIndex);
            list.add(local);
            list.add(Float.floatToRawIntBits(energy));
            list.add(Float.floatToRawIntBits(distance));
        }

        boolean hasDeferredMissing() {
            return !deferredMissing.isEmpty();
        }

        Long2ObjectOpenHashMap<IntArrayList> missingChunks() {
            return deferredMissing;
        }

        void recordHit(long chunkPos, int bitIndex, double damageInc, double segLen) {
            if (damageInc <= 0.0 && segLen <= 0.0) return;
            if (chunkPos != lastCp) {
                lastCp = chunkPos;
                lastDmg = localDamage.get(chunkPos);
                lastLen = localLen.get(chunkPos);
            }
            if (damageInc > 0.0) {
                IntDoubleAccumulator acc = lastDmg;
                if (acc == null) {
                    acc = ACC_POOL.borrow();
                    localDamage.put(chunkPos, acc);
                    lastDmg = acc;
                }
                acc.add(bitIndex, damageInc);
            }
            if (segLen > 0.0) {
                IntDoubleAccumulator acc = lastLen;
                if (acc == null) {
                    acc = ACC_POOL.borrow();
                    localLen.put(chunkPos, acc);
                    lastLen = acc;
                }
                acc.add(bitIndex, segLen);
            }
        }
    }

    static final class ChunkAgg {
        final Int2DoubleOpenHashMap damage = new Int2DoubleOpenHashMap(64);
        final Int2DoubleOpenHashMap passLen = new Int2DoubleOpenHashMap(64);
        final ConcurrentLinkedQueue<IntDoubleAccumulator> qDmg = new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<IntDoubleAccumulator> qLen = new ConcurrentLinkedQueue<>();

        void merge(IntDoubleAccumulator accumulator, boolean isDamage) {
            int sz = accumulator.size();
            if (sz == 0) {
                ACC_POOL.recycle(accumulator);
                return;
            }
            if (isDamage) qDmg.offer(accumulator);
            else qLen.offer(accumulator);
        }

        void drainUnlocked() {
            IntDoubleAccumulator a;
            while ((a = qDmg.poll()) != null) {
                if (a.size() > 0) a.accumulateTo(damage);
                ACC_POOL.recycle(a);
            }
            while ((a = qLen.poll()) != null) {
                if (a.size() > 0) a.accumulateTo(passLen);
                ACC_POOL.recycle(a);
            }
        }

        void clear() {
            damage.clear();
            passLen.clear();
            IntDoubleAccumulator a;
            while ((a = qDmg.poll()) != null) ACC_POOL.recycle(a);
            while ((a = qLen.poll()) != null) ACC_POOL.recycle(a);
        }
    }

    private abstract class BlastTask extends RecursiveAction {
        @Override
        protected final void compute() {
            try {
                computeBlast();
            } catch (Throwable cause) {
                fail(cause);
            }
        }

        protected abstract void computeBlast();
    }


    class RayTracerTask extends BlastTask {
        final int start, end, threshold;

        RayTracerTask(int start, int end, int threshold) {
            this.start = start;
            this.end = end;
            this.threshold = Math.max(1, threshold);
        }

        @Override
        protected void computeBlast() {
            int len = end - start;
            if (len <= threshold) {
                LocalAgg agg = TL_LOCAL_AGG.get();
                agg.clear();
                int completed = 0;
                for (int i = start; i < end; i++) {
                    if (Thread.currentThread().isInterrupted() || destroyFinished != 0) break;
                    if (traceSingle(i, agg, 0L, null, 0, null)) completed++;
                }
                flushDeferredMissing(agg);
                mergeLocalAgg(agg);
                if (completed > 0) {
                    int prev = U.getAndAddInt(ExplosionNukeRayParallelized.this, OFF_PENDING_RAYS, -completed);
                    if (prev - completed == 0) onAllRaysFinished();
                }
            } else {
                int mid = start + (len >>> 1);
                invokeAll(new RayTracerTask(start, mid, threshold), new RayTracerTask(mid, end, threshold));
            }
        }
    }

    class ResumeBatchTask extends BlastTask {
        final long sourceChunk;
        final int[] indices;
        final int start, end, threshold;

        final int[] paths;
        ResumeBatchTask(long sourceChunk, int[] indices, int start, int end, int threshold, int[] paths) {
            this.paths = paths;
            this.sourceChunk = sourceChunk;
            this.indices = indices;
            this.start = start;
            this.end = end;
            this.threshold = Math.max(1, threshold);
        }

        @Override
        protected void computeBlast() {
            int len = end - start;
            if (len <= threshold) {
                LocalAgg agg = TL_LOCAL_AGG.get();
                agg.clear();
                int completed = 0;
                for (int i = start; i < end; i++) {
                    int offset = i * RAY_STRIDE;
                    if (Thread.currentThread().isInterrupted() || destroyFinished != 0) break;
                    if (traceSingle(indices[offset], agg, sourceChunk, indices, offset, paths)) completed++;
                }
                flushDeferredMissing(agg);
                mergeLocalAgg(agg);
                if (completed > 0) {
                    int prev = U.getAndAddInt(ExplosionNukeRayParallelized.this, OFF_PENDING_RAYS, -completed);
                    if (prev - completed == 0) onAllRaysFinished();
                }
            } else {
                int mid = start + (len >>> 1);
                invokeAll(
                        new ResumeBatchTask(sourceChunk, indices, start, mid, threshold, paths),
                        new ResumeBatchTask(sourceChunk, indices, mid, end, threshold, paths));
            }
        }
    }

    /**
     * Компактный неизменяемый снапшот взрывостойкости одного чанка (~10–18 КБ
     * вместо ~300 КБ живого LevelChunk + light engine). Позволяет снять BLAST_LOAD
     * тикет сразу после загрузки чанка без повторных перезагрузок во время трассировки.
     */
    static final class ChunkResistanceSnapshot {
        private volatile boolean touched;
        private static final java.lang.invoke.VarHandle TOUCHED;
        static {
            try {
                TOUCHED = java.lang.invoke.MethodHandles.lookup().findVarHandle(ChunkResistanceSnapshot.class, "touched", boolean.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        final long emptySubMask;
        final SectionRes[] sections;

        private ChunkResistanceSnapshot(long emptySubMask, SectionRes[] sections) {
            this.emptySubMask = emptySubMask;
            this.sections = sections;
        }

        static ChunkResistanceSnapshot fromChunk(ChunkAccess chunk, int subchunkPerChunk) {
            LevelChunkSection[] chunkSections = chunk.getSections();
            int len = Math.min(chunkSections.length, subchunkPerChunk);
            SectionRes[] out = new SectionRes[len];
            long emptyMask = 0L;
            for (int subY = 0; subY < len; subY++) {
                LevelChunkSection sec = chunkSections[subY];
                if (sec == null || sec.hasOnlyAir()) {
                    emptyMask |= (1L << subY);
                    continue;
                }
                SectionRes sr = SectionRes.fromSection(sec);
                if (sr == null) {
                    emptyMask |= (1L << subY);
                } else {
                    out[subY] = sr;
                }
            }
            return new ChunkResistanceSnapshot(emptyMask, out);
        }
    }

    static final class SectionRes {
        private final float singleRes;
        private final float[] uniqueRes;
        private final byte[] nibbles; // 2048 B при <= 16 уникальных сопротивлениях
        private final byte[] bytes;   // 4096 B при 17..256 уникальных сопротивлениях
        private final float[] raw;    // 16384 B редкий фолбэк при > 256 уникальных

        private SectionRes(float singleRes, float[] uniqueRes, byte[] nibbles, byte[] bytes, float[] raw) {
            this.singleRes = singleRes;
            this.uniqueRes = uniqueRes;
            this.nibbles = nibbles;
            this.bytes = bytes;
            this.raw = raw;
        }

        static SectionRes uniform(float r) {
            return r < 0f ? null : new SectionRes(r, null, null, null, null);
        }

        static SectionRes fromSection(LevelChunkSection sec) {
            PalettedContainer<BlockState> container = sec.getStates();
            PalettedContainer.Data<BlockState> data = container.data;
            BitStorage bits = data.storage();
            Palette<BlockState> palette = data.palette();
            if (bits.getBits() == 0 || palette instanceof SingleValuePalette<?>) {
                return uniform(DecodedSection.resistanceOf(palette.valueFor(0)));
            }

            int palSize = palette.getSize();
            float[] unique = new float[16];
            int uniqueCount = 0;

            if (palSize <= DecodedSection.MAX_LUT) {
                int[] palToUnique = new int[palSize];
                boolean overflow = false;
                for (int pi = 0; pi < palSize; pi++) {
                    float r = DecodedSection.resistanceOf(palette.valueFor(pi));
                    int found = -1;
                    for (int ui = 0; ui < uniqueCount; ui++) {
                        if (Float.floatToRawIntBits(unique[ui]) == Float.floatToRawIntBits(r)) {
                            found = ui;
                            break;
                        }
                    }
                    if (found < 0) {
                        if (uniqueCount >= 256) {
                            overflow = true;
                            break;
                        }
                        if (uniqueCount == unique.length) unique = Arrays.copyOf(unique, unique.length << 1);
                        found = uniqueCount++;
                        unique[found] = r;
                    }
                    palToUnique[pi] = found;
                }
                if (!overflow) {
                    if (uniqueCount == 0) return null;
                    if (uniqueCount == 1) return uniform(unique[0]);
                    float[] trimmed = Arrays.copyOf(unique, uniqueCount);
                    if (W2 && uniqueCount <= 4) {
                        int width = uniqueCount == 2 ? 1 : 2;
                        int perByte = 8 / width;
                        byte[] packed = new byte[4096 / perByte];
                        for (int i = 0, pos = 0; i < packed.length; i++) {
                            int value = 0;
                            for (int shift = 0; shift < 8; shift += width)
                                value |= palToUnique[bits.get(pos++)] << shift;
                            packed[i] = (byte) value;
                        }
                        return new SectionRes(0f, trimmed, packed, null, null);
                    }
                    if (uniqueCount <= 16) {
                        byte[] nib = new byte[2048];
                        for (int i = 0; i < 4096; i += 2) {
                            int lo = palToUnique[bits.get(i)] & 0xF;
                            int hi = palToUnique[bits.get(i + 1)] & 0xF;
                            nib[i >>> 1] = (byte) (lo | (hi << 4));
                        }
                        return new SectionRes(0f, trimmed, nib, null, null);
                    } else {
                        byte[] b = new byte[4096];
                        for (int i = 0; i < 4096; i++) {
                            b[i] = (byte) palToUnique[bits.get(i)];
                        }
                        return new SectionRes(0f, trimmed, null, b, null);
                    }
                }
            }

            // Прямая палитра или > 256 уникальных сопротивлений: фолбэк в float[4096].
            float[] raw = new float[4096];
            boolean allAir = true;
            for (int i = 0; i < 4096; i++) {
                float r = DecodedSection.resistanceOf(palette.valueFor(bits.get(i)));
                raw[i] = r;
                if (r >= 0f) allAir = false;
            }
            return allAir ? null : new SectionRes(0f, null, null, null, raw);
        }

        float resistanceAt(int xLocal, int yLocal, int zLocal) {
            if (nibbles != null) {
                int idx = (yLocal << 8) | (zLocal << 4) | xLocal;
                if (nibbles.length == 512) return uniqueRes[(nibbles[idx >>> 3] >>> (idx & 7)) & 1];
                if (nibbles.length == 1024) return uniqueRes[(nibbles[idx >>> 2] >>> ((idx & 3) << 1)) & 3];
                int b = nibbles[idx >>> 1];
                int ui = ((idx & 1) == 0) ? (b & 0xF) : ((b >>> 4) & 0xF);
                return uniqueRes[ui];
            }
            if (bytes != null) {
                return uniqueRes[bytes[(yLocal << 8) | (zLocal << 4) | xLocal] & 0xFF];
            }
            if (raw != null) {
                return raw[(yLocal << 8) | (zLocal << 4) | xLocal];
            }
            return singleRes;
        }
    }
}

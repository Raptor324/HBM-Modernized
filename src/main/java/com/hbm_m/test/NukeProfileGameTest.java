package com.hbm_m.test;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.effect.EntityFalloutRain;
import com.hbm_m.entity.logic.EntityNukeExplosionMK5;
import com.hbm_m.explosion.NuclearExplosionAPI;
import com.hbm_m.explosion.NuclearExplosionConfig;
import com.hbm_m.explosion.command.ExplosionCommandOptions;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.PlatformHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Isolated MK5 profile on a disposable standard overworld. Select with
 * -PgameTestNamespace=mk5_profile. Forge reads the seed from server.properties.
 * Monitor elapsed wall time because GameTestServer ticks without sleeping.
 * Settle verdict: the chunk count must return to the spawn baseline (see SETTLE_TOLERANCE);
 * -Dhbm.nukeProfileLooseSettle=true restores the old first crossing of a peak-derived
 * threshold, which reported the unload pipeline mid-flight as "final".
 */
@GameTestHolder("mk5_profile")
@PrefixGameTestTemplate(false)
public class NukeProfileGameTest {

    private static final int FALLOUT_RANGE_PERCENT = 20;
    /** Реальный бюджет всего цикла; оверрайд -Dhbm.nukeProfileBudgetMinutes (дефолт 60). */
    private static final long REAL_TIME_BUDGET_MS =
            60_000L * Integer.getInteger("hbm.nukeProfileBudgetMinutes", 60);
    /** Окно между spark profiler stop и заключением теста: загрузка профиля на viewer асинхронная. */
    private static final boolean SPARK = Boolean.getBoolean("hbm.nukeProfileSpark");
    private static final long SPARK_UPLOAD_GRACE_MS = SPARK ? 5000 : 0;
    /**
     * Бюджет фазы settle: после ухода взрыва и фоллаута чанки кратера обязаны
     * выгрузиться (тикеты сняты -> сейв -> unload). Застревание в unload queue —
     * утечка тикетов/ссылок, чанки навсегда остаются в куче и душат GC вплоть до OOM.
     * Порог: baseline (снят ДО детонации) + SETTLE_TOLERANCE.
     */
    private static final long UNLOAD_SETTLE_BUDGET_MS = 600_000;
    /** Размах счётчика чанков за минуту, который считается плато (утечка), а не выгрузкой. */
    private static final int PLATEAU_JITTER = 16;
    /**
     * Допуск над baseline: всё, что выше, - чанки, не вернувшиеся в выгрузку (один
     * ванильный unknown-тикет держит 625 чанков). Запас на отставание конвейера выгрузки.
     */
    private static final int SETTLE_TOLERANCE = 64;
    /** A/B: старый порог baseline + max(256, peak/25) — первое пересечение mid-flight. */
    private static final boolean LOOSE_SETTLE = Boolean.getBoolean("hbm.nukeProfileLooseSettle");

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    // ── Активный монитор (монитор живёт на серверном тике, не в гейт-фреймворке) ──

    private static volatile Monitor active;
    private static W1ChunkProbe probe;
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> VERIFY =
            net.minecraft.server.level.TicketType.create("hbm_m_w1_verify",
                    java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));

    private static final class Monitor {
        final GameTestHelper helper;
        final ServerLevel level;
        final EntityNukeExplosionMK5 nuke;
        final BlockPos[] markers;
        /** Счётчик чанков ДО детонации — передаётся снаружи: конструктор монитора уже после start(). */
        final int baselineChunks;
        final long startMs = System.currentTimeMillis();
        final Slice slice = Boolean.getBoolean("hbm.mk5Slice") ? new Slice() : null;
        int peakChunks;
        long settleStartMs;
        long verificationStart;
        boolean verified;
        net.minecraft.world.level.ChunkPos held;

        void releaseVerification() {
            if (held == null) return;
            level.getChunkSource().removeRegionTicket(VERIFY, held, 1, held);
            held = null;
        }

        boolean verifyFar(long now, int chunks) {
            var marker = nuke.carvedDiskMarker();
            if (marker == null) throw new IllegalStateException("No far W1 surface marker");
            if (now - verificationStart > 90000) throw new IllegalStateException("W1 reload/settle timed out");
            var pos = new net.minecraft.world.level.ChunkPos(marker);
            if (held == null) {
                if (!com.hbm_m.platform.BlastGenerationHooks.unloaded(level, pos)) return false;
                if (verified) return chunks <= baselineChunks + SETTLE_TOLERANCE;
                held = pos;
                level.getChunkSource().addRegionTicket(VERIFY, pos, 1, pos);
                return false;
            }
            var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos.toLong());
            var chunk = com.hbm_m.platform.BlastGenerationHooks.ticking(holder);
            if (chunk == null) return false;
            int sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, marker);
            if (!chunk.getBlockState(marker).isAir() || sky != 15)
                throw new IllegalStateException("W1 reload " + marker + " state=" + chunk.getBlockState(marker) + " sky=" + sky);
            MainRegistry.LOGGER.info("[MK5-W1] far BLOCK_TICKING marker={} air=true sky={}", marker, sky);
            verified = true;
            releaseVerification();
            return false;
        }
        boolean settled;
        boolean dumpedTickets;
        boolean sampledStuckLoads;
        int finalChunks;
        long windowStartMs;
        int windowMin;
        int windowMax;
        boolean plateau;
        long lastLogMs = System.currentTimeMillis();
        double msptSum;
        double msptMax;
        int samples;
        volatile boolean profilerStopped;
        long graceUntil;
        boolean dumpedHeap;
        volatile long lastPost = System.nanoTime();
        final int[] intervals = new int[2001];
        long longestUs;
        int ticks, over50, over100;

        void recordInterval() {
            long now = System.nanoTime();
            long us = (now - lastPost) / 1000;
            lastPost = now;
            longestUs = Math.max(longestUs, us);
            ticks++;
            if (us > 50_000) over50++;
            if (us > 100_000) over100++;
            intervals[(int) Math.min(2000, (us + 999) / 1000)]++;
        }

        int percentile(int permille) {
            long seen = 0;
            for (int i = 0; i < intervals.length; i++) {
                seen += intervals[i];
                if (seen * 1000 >= (long) ticks * permille) return i;
            }
            return 2000;
        }

        void watch(Thread server) {
            Thread watcher = new Thread(() -> {
                long gapKey = 0, gapStart = 0;
                java.util.Map<String, Integer> stacks = null;
                int samples = 0;
                while (active == this && server.isAlive()) {
                    java.util.concurrent.locks.LockSupport.parkNanos(100_000_000L);
                    long now = System.nanoTime();
                    long last = lastPost;
                    if (last != gapKey) {
                        // Серверный поток снова тикает: раскладываем закрывшуюся паузу по всем
                        // снимкам — один снимок на паузу не показывал, чем она была заполнена.
                        if (stacks != null && !stacks.isEmpty() && (now - gapStart) / 1_000_000 >= 250) {
                            long total = (now - gapStart) / 1_000_000;
                            MainRegistry.LOGGER.warn("[HBM NUKE-PROFILE] server stall {}ms ending at t={}ms, samples={}",
                                    total, System.currentTimeMillis() - startMs, samples);
                            stacks.entrySet().stream()
                                    .sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed())
                                    .limit(3)
                                    .forEach(e -> MainRegistry.LOGGER.warn("[HBM NUKE-PROFILE]   x{} {}", e.getValue(), e.getKey()));
                        }
                        gapKey = last;
                        gapStart = now;
                        stacks = new java.util.LinkedHashMap<>();
                        samples = 0;
                        continue;
                    }
                    if (profilerStopped || (now - gapStart) / 1_000_000 < 250) continue;
                    StackTraceElement[] frames = server.getStackTrace();
                    if (lastPost != last) continue;
                    int end = Math.min(frames.length, 26);
                    for (int i = 0; i < frames.length && i < 26; i++) {
                        if (frames[i].getClassName().startsWith("com.hbm_m") && !frames[i].getClassName().contains(".test.")) {
                            end = i + 1;
                            break;
                        }
                    }
                    samples++;
                    stacks.merge(java.util.Arrays.toString(java.util.Arrays.copyOfRange(frames, 0, end)), 1, Integer::sum);
                }
            }, "MK5 test stall sampler");
            watcher.setDaemon(true);
            watcher.start();
        }

        /**
         * Одноразовый семплер на случай, когда чанки после взрыва перестали
         * выгружаться: синхронный getChunk(x, z) на серверном потоке ставит
         * ванильный ticket "unknown" (1 тик жизни) и держит вокруг себя 625
         * чанков. Ловим стек серверного потока прямо во время загрузки.
         */
        void sampleStuckChunkLoads(Thread server) {
            Thread sampler = new Thread(() -> {
                java.util.Map<String, Integer> callers = new java.util.HashMap<>();
                int loads = 0, samples = 0, bursts = 0, burstsWithLoads = 0;
                // Bursts: the loader may not be busy in every window, keep sampling while the
                // test is still settling and stop once two bursts have caught it.
                while (active == this && server.isAlive() && bursts++ < 8 && burstsWithLoads < 2) {
                    long until = System.nanoTime() + 2_000_000_000L;
                    int before = loads;
                    while (System.nanoTime() < until && active == this && server.isAlive()) {
                        samples++;
                        StackTraceElement[] frames = server.getStackTrace();
                        for (int i = 0; i < frames.length; i++) {
                            if (!frames[i].getMethodName().startsWith("getChunk")
                                    || !frames[i].getClassName().endsWith("ServerChunkCache")) continue;
                            loads++;
                            int end = i;
                            while (end < frames.length && end < i + 18
                                    && (frames[end].getClassName().startsWith("net.minecraft")
                                        || frames[end].getClassName().startsWith("com.hbm_m"))) {
                                end++;
                                if (frames[end - 1].getClassName().startsWith("com.hbm_m")
                                        && !frames[end - 1].getClassName().contains(".test.")) break;
                            }
                            String key = java.util.Arrays.toString(java.util.Arrays.copyOfRange(frames, i, end));
                            callers.merge(key, 1, Integer::sum);
                            break;
                        }
                        java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
                    }
                    if (loads > before) burstsWithLoads++;
                    java.util.concurrent.locks.LockSupport.parkNanos(1_000_000_000L);
                }
                MainRegistry.LOGGER.warn("[HBM NUKE-PROFILE] stuck-load sampler: {} sync chunk loads in {} samples over {} bursts",
                        loads, samples, bursts);
                callers.entrySet().stream()
                        .sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed())
                        .limit(4)
                        .forEach(e -> MainRegistry.LOGGER.warn("[HBM NUKE-PROFILE] stuck-load caller x{}: {}",
                                e.getValue(), e.getKey()));
            }, "MK5 stuck-load sampler");
            sampler.setDaemon(true);
            sampler.start();
        }

        Monitor(GameTestHelper helper, ServerLevel level, EntityNukeExplosionMK5 nuke,
                BlockPos[] markers, int baselineChunks) {
            this.helper = helper;
            this.level = level;
            this.nuke = nuke;
            this.markers = markers;
            this.baselineChunks = baselineChunks;
            this.peakChunks = baselineChunks;
        }
    }

    /** Тик из MainRegistry SERVER_POST: виталки и завершение теста. */
    /** Optional, deliberately incomplete blast. Stop after sampling the first outer annulus. */
    private static final class Slice {
        private final java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
        private final com.sun.management.OperatingSystemMXBean os =
                (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        private final java.util.Map<Long, Long> starts = new java.util.HashMap<>();
        private long cpuStart, processStart;
        private boolean measured;

        private void startCpu() {
            if (!threads.isThreadCpuTimeEnabled()) threads.setThreadCpuTimeEnabled(true);
            cpuStart = System.nanoTime();
            processStart = os.getProcessCpuTime();
            for (long id : threads.getAllThreadIds()) starts.put(id, threads.getThreadCpuTime(id));
        }

        private void endCpu() {
            double elapsed = System.nanoTime() - cpuStart;
            double process = (os.getProcessCpuTime() - processStart) / elapsed;
            int[] n = new int[4];
            long[] times = new long[4];
            String other = "";
            long hottest = 0;
            for (var info : threads.getThreadInfo(threads.getAllThreadIds())) {
                if (info == null) continue;
                long id = info.getThreadId();
                long time = threads.getThreadCpuTime(id);
                if (time < 0) continue;
                long delta = Math.max(0, time - starts.getOrDefault(id, 0L));
                String name = info.getThreadName();
                int group = name.startsWith("Worker-Main-") ? 0 : name.equals("Server thread") ? 1
                        : name.startsWith("ForkJoinPool-") ? 2 : 3;
                n[group]++;
                times[group] += delta;
                if (group == 3 && delta > hottest) {
                    hottest = delta;
                    other = name;
                }
            }
            MainRegistry.LOGGER.info(String.format(java.util.Locale.ROOT,
                    "[MK5-SLICE] seconds=%.3f processors=%d processCores=%.3f workerMain=%d/%.3f server=%d/%.3f forkJoin=%d/%.3f other=%d/%.3f hottestOther=%s/%.3f",
                    elapsed / 1e9, Runtime.getRuntime().availableProcessors(), process, n[0], times[0] / elapsed,
                    n[1], times[1] / elapsed, n[2], times[2] / elapsed, n[3], times[3] / elapsed, other, hottest / elapsed));
        }

        boolean tick(Monitor m, long ms) {
            if (ms < 25000) return false;
            var engine = m.nuke.profileEngine();
            if (engine == null || m.nuke.isRemoved() || engine.hasFailed())
                throw new IllegalStateException("Profile requires a running parallel blast");
            if (cpuStart == 0) startCpu();
            if (!measured && System.nanoTime() - cpuStart >= 10_000_000_000L) {
                endCpu();
                measured = true;
                report(m, ms);
            }
            if (!measured || ms < 45000 || (engine.outerSamples() < 512 && ms < 190000)) return false;
            report(m, ms);
            // Once, after all timing samples and before releasing any tickets.
            long before = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
            System.gc();
            long after = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
            MainRegistry.LOGGER.info("[MK5-SLICE] beforeGC={}MiB afterExplicitGC={}MiB peakChunks={} ending partial blast",
                    before >> 20, after >> 20, m.peakChunks);
            return true;
        }

        private void report(Monitor m, long ms) {
            MainRegistry.LOGGER.info("[MK5-SLICE] elapsedMs={} {} {}", ms,
                    com.hbm_m.platform.BlastGenerationHooks.ticketHistogram(m.level), m.nuke.profileEngine().sliceReport());
        }
    }

    public static void serverTick(MinecraftServer server) {
        W1ChunkProbe current = probe;
        if (current != null) {
            try {
                if (!current.tick()) return;
                probe = null;
                current.release();
                current.helper.succeed();
            } catch (Throwable failure) {
                probe = null;
                try {
                    current.release();
                } catch (Throwable cleanup) {
                    failure.addSuppressed(cleanup);
                }
                MainRegistry.LOGGER.error("[MK5-W1] probe failed", failure);
                failLater(current.helper, "W1 failed: " + failure);
            }
            return;
        }
        Monitor m = active;
        if (m == null) return;
        if (!m.profilerStopped) m.recordInterval();
        long now = System.currentTimeMillis();
        boolean nukeAlive = m.nuke != null && !m.nuke.isRemoved();
        int fallout = countFallout(m.level);
        int chunks = m.level.getChunkSource().getLoadedChunksCount();
        if (chunks > m.peakChunks) m.peakChunks = chunks;

        if (m.slice != null) {
            try {
                if (!m.slice.tick(m, now - m.startMs)) return;
                active = null;
                m.nuke.discard();
                m.helper.succeed();
            } catch (RuntimeException error) {
                active = null;
                m.nuke.discard();
                failLater(m.helper, "MK5 slice failed: " + error);
            }
            return;
        }

        if (now - m.lastLogMs >= 1000) {
            m.msptSum += PlatformHooks.averageTickMs(m.level.getServer());
            m.msptMax = Math.max(m.msptMax, PlatformHooks.averageTickMs(m.level.getServer()));
            m.samples++;
            MainRegistry.LOGGER.info(
                    "[HBM NUKE-PROFILE] t={}ms mspt={} chunks={} peak={} entities={} mem={}/{}MB nukeAlive={} fallout={}",
                    now - m.startMs,
                    (long) PlatformHooks.averageTickMs(server),
                    chunks,
                    m.peakChunks,
                    countEntities(m.level),
                    (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20,
                    Runtime.getRuntime().maxMemory() >> 20,
                    nukeAlive,
                    fallout);
            sampleTickQueues(m);
            long usedMiB = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20;
            if (!m.dumpedHeap && usedMiB >= Long.getLong("hbm.nukeDumpMiB", Long.MAX_VALUE)) {
                m.dumpedHeap = true;
                dumpLiveHeap();
            }
            m.lastLogMs = now;
        }

        if (m.verificationStart != 0) {
            try {
                if (!m.verifyFar(now, chunks)) return;
                m.finalChunks = chunks;
                active = null;
                finish(m);
            } catch (RuntimeException error) {
                active = null;
                m.releaseVerification();
                failLater(m.helper, "W1 verification failed: " + error);
            }
            return;
        }
        boolean settled = false;
        boolean settleBudgetOut = false;
        if (!nukeAlive && fallout == 0) {
            if (m.settleStartMs == 0) {
                m.settleStartMs = now;
                m.windowStartMs = now;
                m.windowMin = chunks;
                m.windowMax = chunks;
            }
            // Утечка — это плато с дрожью в несколько чанков (выгрузка/догрузка одного и
            // того же чанка), поэтому сравниваем размах за минуту, а не точное значение.
            if (now - m.windowStartMs >= 60_000L) {
                if (m.windowMax - m.windowMin <= PLATEAU_JITTER) m.plateau = true;
                m.windowStartMs = now;
                m.windowMin = chunks;
                m.windowMax = chunks;
            } else {
                m.windowMin = Math.min(m.windowMin, chunks);
                m.windowMax = Math.max(m.windowMax, chunks);
            }
            int threshold = m.baselineChunks + (LOOSE_SETTLE ? Math.max(256, m.peakChunks / 25) : SETTLE_TOLERANCE);
            m.finalChunks = chunks;
            settled = chunks <= threshold;
            if (!settled && !m.dumpedTickets && now - m.settleStartMs > 15_000) {
                m.dumpedTickets = true;
                try {
                    var path = java.nio.file.Files.createTempDirectory(java.nio.file.Path.of("."), "mk5-tickets-");
                    m.level.saveDebugReport(path);
                    MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] Ticket report {}", path);
                } catch (java.io.IOException e) {
                    MainRegistry.LOGGER.warn("[HBM NUKE-PROFILE] Cannot save ticket report", e);
                }
            }
            if (!settled && !m.sampledStuckLoads && now - m.settleStartMs > 20_000) {
                m.sampledStuckLoads = true;
                m.sampleStuckChunkLoads(Thread.currentThread());
            }
            // Плато после первого полноценного окна (отчёт и семплеры уже отработали):
            // дальнейшее ожидание до UNLOAD_SETTLE_BUDGET_MS ничего не даст.
            settleBudgetOut = now - m.settleStartMs > UNLOAD_SETTLE_BUDGET_MS || m.plateau;
            m.settled = settled;
        }

        boolean cycleDone = !nukeAlive && fallout == 0 && (settled || settleBudgetOut);
        boolean budgetExceeded = now - m.startMs > REAL_TIME_BUDGET_MS;
        if (!cycleDone && !budgetExceeded) return;

        if (!m.profilerStopped) {
            MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] SERVER_POST intervals ticks={} p50={}ms p95={}ms p99={}ms p999={}ms max={}us over50={} over100={}",
                    m.ticks, m.percentile(500), m.percentile(950), m.percentile(990), m.percentile(999),
                    m.longestUs, m.over50, m.over100);
            // Фаза 1: остановить профайлер и дать ему время выгрузить профиль на viewer —
            // сервер умирает сразу после заключения теста, ссылка не успевает уйти в лог.
            if (SPARK) stopSpark(m.level.getServer());
            m.profilerStopped = true;
            m.graceUntil = now + SPARK_UPLOAD_GRACE_MS;
            return;
        }
        if (now < m.graceUntil) return;

        if (cycleDone && settled && com.hbm_m.platform.BlastGenerationHooks.enabled()
                && Integer.getInteger("hbm.nukeProfileStrength", 2000) >= 2000
                && ModClothConfig.get().explosionAlgorithm != 0) {
            m.verificationStart = now;
            MainRegistry.LOGGER.info("[MK5-W1] initial settle elapsedMs={} chunks={}", now - m.startMs, chunks);
            return;
        }
        active = null;
        if (cycleDone) {
            finish(m);
        } else {
            failLater(m.helper, "explosion cycle did not complete within budget (nukeAlive="
                    + nukeAlive + ", fallout=" + fallout + ") — engine wedged or too slow");
        }
    }

    /**
     * {@link GameTestHelper#fail(String)} только бросает GameTestAssertException, и
     * гейт-фреймворк ловит её лишь внутри тела теста и его runAtTickTime-задач.
     * Монитор живёт в SERVER_POST: там исключение глотает MainRegistry, тест остаётся
     * «идущим» до таймаута в timeoutTicks (часы пустого лога [_]). Поэтому провал
     * раскладываем в собственный контекст теста — на текущий тик самого теста.
     */
    private static void failLater(GameTestHelper helper, String message) {
        helper.runAtTickTime(helper.getTick(), () -> helper.fail(message));
    }

    /** Сброс (сервер остановился). */
    public static void reset() {
        if (active != null) active.releaseVerification();
        active = null;
        W1ChunkProbe current = probe;
        probe = null;
        if (current != null) current.release();
    }

    @GameTest(template = "empty15x7x15", batch = "nuke_profile", timeoutTicks = 20_000_000)
    public static void craterFormsAndPerfLogged(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Long expected = Long.getLong("hbm.nukeProfileSeed");
        if (expected != null && expected != level.getSeed()) {
            helper.fail("Unexpected world seed " + level.getSeed() + ", expected " + expected);
            return;
        }
        BlockPos anchor = helper.absolutePos(new BlockPos(7, 0, 7));
        if (Boolean.getBoolean("hbm.mk5Smoke")) {
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, anchor.getX(), anchor.getZ());
            MainRegistry.LOGGER.info("[MK5-SMOKE] seed={} anchor={} surface={} heapMiB={} W1={}",
                    level.getSeed(), anchor, surface, Runtime.getRuntime().maxMemory() >> 20,
                    com.hbm_m.platform.BlastGenerationHooks.enabled());
            if (surface <= com.hbm_m.platform.LevelHooks.minY(level) + 10) helper.fail("Expected normal terrain");
            else helper.succeed();
            return;
        }
        if (Boolean.getBoolean("hbm.w1Probe")) {
            if (probe != null) throw new IllegalStateException("W1 probe already active");
            probe = new W1ChunkProbe(helper, anchor);
            return;
        }
        int strength = Integer.getInteger("hbm.nukeProfileStrength", 2000);

        // Детонация на РЕАЛЬНОЙ поверхности: арена ваниллой уходит под землю (y=-59),
        // кратер должен резать настоящий рельеф, а не подземный камень.
        int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE, anchor.getX(), anchor.getZ());
        BlockPos center = new BlockPos(anchor.getX(), surfaceY, anchor.getZ());

        // Регрессионные маркеры кратера: камень на поверхности вокруг эпицентра —
        // после взрыва обязаны стать воздухом.
        BlockPos[] markers = {
                center,
                center.offset(0, 0, -3),
                center.offset(-3, 0, 0),
                center.offset(3, 0, 0)
        };
        for (BlockPos marker : markers) {
            level.setBlock(marker, Blocks.STONE.defaultBlockState(), 3);
        }

        // Ограничение длительности: масштаб фоллаута = length*2.5*percent/100.
        ModClothConfig.get().falloutRangePercent = FALLOUT_RANGE_PERCENT;

        NuclearExplosionConfig cfg = NuclearExplosionConfig.builder(25)
                .fallout(true)
                .radiation(true)
                .mushroomType(0)
                .build();
        // start(): финальная сила = round(25 * amplifier) * 2 → amplifier = strength/50
        ExplosionCommandOptions opt = new ExplosionCommandOptions(
                true, true, true, true, strength / 50.0f, true, true);

        MainRegistry.LOGGER.info(
                "[HBM NUKE-PROFILE] detonating strength={} at ({},{},{}) surfaceY={} falloutRange={}% realBudget=configurable",
                strength, center.getX(), center.getY(), center.getZ(), surfaceY, FALLOUT_RANGE_PERCENT);
        if (SPARK) startSpark(level.getServer());
        // ДО детонации: конструктор монитора выполняется уже после start(), когда
        // движок мог успеть начать загрузку чанков кратера
        int baselineChunks = level.getChunkSource().getLoadedChunksCount();
        EntityNukeExplosionMK5 nuke = NuclearExplosionAPI.start(
                level, center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5, cfg, opt);
        check(nuke != null, "explosion entity must spawn");

        active = new Monitor(helper, level, nuke, markers, baselineChunks);
        MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] seed={}", level.getSeed());
        active.watch(Thread.currentThread());
        // Тест завершит монитор через helper.succeed()/fail() на серверном тике.
    }

    /** Spark уже в runtime-classpath гейм-тестов — дёргаем его консольной командой. */
    private static void startSpark(MinecraftServer server) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4), "spark profiler start");
        MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] spark profiler start dispatched (viewer link appears on stop)");
    }

    private static void stopSpark(MinecraftServer server) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4), "spark profiler stop");
        MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] spark profiler stop dispatched — grab the viewer link above");
    }

    private static void sampleTickQueues(Monitor m) {
        int ticking = 0;
        long blocks = 0, fluids = 0;
        //? if <26.1 {
        var map = (com.hbm_m.mixin.ChunkMapAccessor) m.level.getChunkSource().chunkMap;
        for (var holder : map.invokeGetChunks()) {
        //?} else {
        /*// 26.x: ChunkMap#getChunks gibt es nicht mehr; visibleChunkMap ist public (ChunkMapAccessor entfaellt).
        for (var holder : m.level.getChunkSource().chunkMap.getChunks()) {
        *///?}
            var chunk = holder.getTickingChunk();
            if (chunk == null) continue;
            ticking++;
            blocks += chunk.getBlockTicks().count();
            fluids += chunk.getFluidTicks().count();
        }
        MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] ticking={} blockTicks={} fluidTicks={}", ticking, blocks, fluids);
    }

    // Opt in only on a separate diagnostic run. A live dump forces a full GC.
    private static void dumpLiveHeap() {
        try {
            var path = java.nio.file.Path.of("mk5-" + System.currentTimeMillis() + ".hprof").toAbsolutePath();
            java.lang.management.ManagementFactory.getPlatformMXBean(
                    com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(path.toString(), true);
            MainRegistry.LOGGER.info("[HBM NUKE-PROFILE] live heap saved to {}", path);
        } catch (Exception ex) {
            MainRegistry.LOGGER.warn("[HBM NUKE-PROFILE] heap dump failed", ex);
        }
    }

    private static void finish(Monitor m) {
        long total = System.currentTimeMillis() - m.startMs;

        for (BlockPos marker : m.markers) {
            if (!m.level.getBlockState(marker).isAir()) {
                failLater(m.helper, "crater did not form: marker at " + marker.toShortString() + " is not air"
                        + " — carve/publish pipeline is broken (SectionSnapshot.changed regression?)");
                return;
            }
        }

        if (!m.settled) {
            failLater(m.helper, "crater chunks did not unload after explosion: peak=" + m.peakChunks
                    + " final=" + m.finalChunks + " baseline=" + m.baselineChunks
                    + " — leaked tickets/refs keep chunks resident (memory leak / OOM regression)");
            return;
        }

        MainRegistry.LOGGER.info(
                "[HBM NUKE-PROFILE] FINISHED in {} ms: mspt avg={} max={} over {} samples — crater verified (all markers air), chunks unloaded peak={} final={} baseline={}",
                total,
                m.samples == 0 ? -1 : String.format("%.1f", m.msptSum / m.samples),
                String.format("%.1f", m.msptMax),
                m.samples,
                m.peakChunks,
                m.finalChunks,
                m.baselineChunks);
        m.helper.succeed();
    }

    private static int countFallout(ServerLevel level) {
        List<? extends EntityFalloutRain> list =
                level.getEntities(ModEntities.NUKE_FALLOUT_RAIN.get(), e -> true);
        return list.size();
    }

    private static int countEntities(ServerLevel level) {
        int n = 0;
        for (Entity ignored : level.getAllEntities()) n++;
        return n;
    }
}

package com.hbm_m.client.dev;

import com.hbm_m.config.ModClothConfig;
import com.hbm_m.entity.ModEntities;
import com.hbm_m.entity.logic.EntityNukeExplosionMK5;
import com.hbm_m.explosion.NuclearExplosionAPI;
import com.hbm_m.explosion.NuclearExplosionConfig;
import com.hbm_m.explosion.command.ExplosionCommandOptions;
import com.hbm_m.platform.Mk5BenchWorld;
import dev.architectury.event.events.common.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;

import java.io.*;
import java.nio.file.*;
import java.lang.management.ManagementFactory;

/** Opt-in singleplayer benchmark. Each run uses a private copy of MK5Bench. */
public final class Mk5ClientBench {
    private static final String MODE = System.getProperty("hbm.mk5Client");
    public static final boolean ENABLED = MODE != null;
    private static final long SEED = 427132820924048231L;
    private static final boolean WARM = "warm".equals(MODE) || "expand".equals(MODE);
    private static long first, next, start, end, lastTick;
    private static int title;
    private static final int DUMP_READS = Integer.getInteger("hbm.mk5DumpReads", 0);
    private static boolean dumped, exported, sampledSky, sampledReturn;

    private static void auditSky(net.minecraft.world.level.Level level, String stage, java.util.Set<Long> tracked) {
        int checked = 0, dark = 0, outside = 0;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int cz = -5; cz <= 5; cz++) for (int cx = -5; cx <= 5; cx++) {
            var chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            boolean visible = tracked.contains(chunk.getPos().toLong());
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int y = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) + 1;
                pos.set((cx << 4) + x, y, (cz << 4) + z);
                if (!chunk.getBlockState(pos).isAir()) continue;
                boolean dim = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) < 15;
                if (!visible) {
                    if (dim) outside++;
                    continue;
                }
                checked++;
                if (dim) dark++;
            }
        }
        System.out.println("[MK5-SKY] " + stage + " tracked=" + tracked.size() + " checked=" + checked
                + " dark=" + dark + " outsideDark=" + outside);
    }
    private static final java.lang.management.MemoryPoolMXBean OLD = ENABLED
            ? ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> "G1 Old Gen".equals(p.getName())).findFirst().orElse(null)
            : null;
    private static String lastScreen = "";
    private static long boot;
    private static boolean positioned;
    private static volatile boolean done;
    private static EntityNukeExplosionMK5 nuke;
    private static com.hbm_m.explosion.ExplosionNukeRayParallelized engine;
    private static volatile PrintWriter frames;
    private static PrintWriter ticks;
    private static final Path STOP = Path.of("finish.flag");
    private static final boolean REVISIT = Files.exists(Path.of("revisit.flag"));
    private static int move;

    private Mk5ClientBench() {}

    public static void install() {
        if (!Path.of("benchmark.flag").toFile().isFile()) throw new IllegalStateException("Missing isolated benchmark directory");
        try {
            ticks = new PrintWriter(Files.newBufferedWriter(Path.of("ticks.csv")));
            frames = new PrintWriter(Files.newBufferedWriter(Path.of("frames.csv")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        TickEvent.SERVER_POST.register(Mk5ClientBench::tick);
    }

    public static void frame() {
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            long now = System.nanoTime();
            if (boot == 0) boot = now;
            String name = mc.screen == null ? "none" : mc.screen.getClass().getName();
            if (!name.equals(lastScreen)) {
                lastScreen = name;
                mark("screen=" + name);
            }
            if (now-boot > 120_000_000_000L) {
                mark("startupTimeout");
                mc.stop();
                return;
            }
        }
        if ("warm".equals(MODE) && mc.screen instanceof TitleScreen && ++title == 120)
            Mk5BenchWorld.create(mc, SEED);
        PrintWriter out = frames;
        if (out != null && mc.level != null) out.println(System.nanoTime());
    }

    private static void mark(String event) {
        System.out.println("[MK5CLIENT] " + event + " " + System.currentTimeMillis() + " " + System.nanoTime());
    }

    // Sample the same columns across targets without loading or ticking any extra chunks.
    private static final int[] WATER_Y = {-48, -32, -16, 0, 16, 32, 48, 61, 62, 63, 64, 80};
    private static void sampleWater(net.minecraft.server.level.ServerLevel level, long now) {
        int[][] counts = new int[WATER_Y.length][7];
        int[][] lava = new int[WATER_Y.length][7];
        for (int cx = -4; cx <= 4; cx++) for (int cz = -9; cz <= -1; cz++) {
            var chunk = com.hbm_m.explosion.BlastChunkUtil.liveChunkNow(level, net.minecraft.world.level.ChunkPos.asLong(cx, cz));
            if (chunk == null) continue;
            for (int i = 0; i < WATER_Y.length; i++) {
                int y = WATER_Y[i];
                int[] row = counts[i];
                row[0]++;
                lava[i][0]++;
                var section = chunk.getSections()[level.getSectionIndex(y)];
                if (section.hasOnlyAir()) continue;
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                    var state = section.getBlockState(x, y & 15, z);
                    boolean molten = state.is(net.minecraft.world.level.block.Blocks.LAVA);
                    if (!molten && !state.is(net.minecraft.world.level.block.Blocks.WATER)) continue;
                    int depth = state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL);
                    int edge = x == 0 || z == 0 || x == 15 || z == 15 ? 0 : 1;
                    (molten ? lava[i] : row)[(depth == 0 ? 1 : depth < 8 ? 3 : 5) + edge]++;
                }
            }
        }
        for (int i = 0; i < WATER_Y.length; i++) {
            int[] r = counts[i];
            ticks.println("water," + now + "," + WATER_Y[i] + "," + r[0] + "," + r[1] + "," + r[2]
                    + "," + r[3] + "," + r[4] + "," + r[5] + "," + r[6]);
            r = lava[i];
            ticks.println("lava," + now + "," + WATER_Y[i] + "," + r[0] + "," + r[1] + "," + r[2]
                    + "," + r[3] + "," + r[4] + "," + r[5] + "," + r[6]);
        }
    }

    private static void auditResistance() {
        var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        int blocks = 0, states = 0;
        for (var block : registry) {
            blocks++;
            float max = 0;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                states++;
                float r = com.hbm_m.explosion.ExplosionNukeRayBatched.getNukeResistance(state);
                if (block instanceof com.hbm_m.block.gas.BlockGasBase && r != 0)
                    throw new IllegalStateException("MK5 gas resistance " + state);
                max = Math.max(max, r);
            }
            if (block.getExplosionResistance() >= 10000 || max >= 10000 || !Float.isFinite(max))
                System.out.println("[MK5-RES] " + registry.getKey(block) + " raw=" + block.getExplosionResistance() + " max=" + max);
        }
        System.out.println("[MK5-RES] blocks=" + blocks + " states=" + states);
    }

    private static void tick(MinecraftServer server) {
        if (done || server.getPlayerList().getPlayers().isEmpty()) return;
        var level = server.overworld();
        var player = server.getPlayerList().getPlayers().get(0);
        if (!positioned) {
            if (level.getSeed() != SEED || !"MK5Bench".equals(server.getWorldData().getLevelName()))
                throw new IllegalStateException("Unexpected world");
            if (!WARM) auditResistance();
            player.setGameMode(GameType.SPECTATOR);
            player.connection.teleport(7.5, 265, -85.5, 0, 55);
            first = System.nanoTime();
            positioned = true;
            int scheduledAt = server.getTickCount();
            for (int delay : new int[]{1, 3, 8, 30}) {
                com.hbm_m.explosion.ExplosionDelays.after(level, delay, () -> {
                    int actual = server.getTickCount() - scheduledAt;
                    System.out.println("[MK5-DELAY] requested=" + delay + " actual=" + actual);
                });
            }
            if (Boolean.getBoolean("hbm.craterAuto")) {
                com.hbm_m.client.render.debug.CraterProfiler.key(true,false,false);
                com.hbm_m.client.render.debug.CraterProfiler.key(false,true,false);
            }
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> System.out.println("[MK5CLIENT] viewport " + mc.getWindow().getWidth()
                    + "x" + mc.getWindow().getHeight()));
            if (Boolean.getBoolean("hbm.mk5StageJfr") && jdk.jfr.FlightRecorder.isAvailable()) {
                for (var recording : jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings()) {
                    if (recording.getState() == jdk.jfr.RecordingState.RUNNING
                            && recording.getDestination() != null
                            && recording.getDestination().getFileName().toString().equals("client.jfr")) {
                        recording.enable("minecraft.ChunkGeneration").withoutThreshold().withoutStackTrace();
                    }
                }
                System.out.println("[MK5-STAGES] collectors=" + ManagementFactory.getGarbageCollectorMXBeans()
                        .stream().map(java.lang.management.MemoryManagerMXBean::getName).toList());
            }
            mark("ready");
        }
        long now = System.nanoTime();
        long interval = lastTick == 0 ? 0 : now - lastTick;
        lastTick = now;
        ticks.println(now + "," + interval);
        //? if >= 1.21.1 && < 26.1 {
        /*if (!WARM) ticks.println("mspt100," + now + "," + server.getAverageTickTimeNanos());
        *///?}
        if (now < next) return;
        next = now + 1_000_000_000L;
        if (!WARM && (now - first) / 1_000_000_000L % 10 == 0) {
            System.out.println("[MK5-HOLDERS] " + now + " " +
                    com.hbm_m.platform.BlastGenerationHooks.ticketHistogram(level)
                    + " scheduledFluids=" + level.getFluidTicks().count()
                    + " constrained=" + com.hbm_m.explosion.CraterPressure.constrained());
        }
        if (!WARM) sampleWater(level, now);
        var rt = Runtime.getRuntime();
        int rain = level.getEntities(ModEntities.NUKE_FALLOUT_RAIN.get(), e -> true).size();
        long cpu = ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime();
        ticks.println("s," + now + "," + (rt.totalMemory()-rt.freeMemory()) + "," + level.getChunkSource().getLoadedChunksCount() + "," + cpu + "," + rain);
        ticks.println("p," + now + "," + player.getX() + "," + player.getY() + "," + player.getZ()
                + "," + player.getYRot() + "," + player.getXRot());
        ticks.flush();
        frames.flush();
        if (!WARM && start == 0 && now - first > 20_000_000_000L) {
            start = now;
            mark("blast");
            ModClothConfig.get().falloutRangePercent = 20;
            var config = NuclearExplosionConfig.builder(25).fallout(true).radiation(true).mushroomType(0).build();
            nuke = NuclearExplosionAPI.start(level, 7.5, 121, 7.5, config,
                    new ExplosionCommandOptions(true,true,true,true,Integer.parseInt(MODE)/50f,true,true));
            if (nuke == null) throw new IllegalStateException("MK5 spawn failed");
        }
        if (!exported && nuke != null && nuke.profileEngine() != null) engine = nuke.profileEngine();
        if (OLD != null && !WARM) {
            var collected = OLD.getCollectionUsage();
            ticks.println("old," + now + "," + OLD.getUsage().getUsed() + ","
                    + (collected == null ? -1 : collected.getUsed()) + ","
                    + (engine == null ? -1 : engine.benchmarkReads()));
        }
        if (!dumped && DUMP_READS > 0 && engine != null && engine.benchmarkReads() >= DUMP_READS) {
            dumped = true;
            ticks.flush();
            System.out.println("[MK5-HEAP] reads=" + engine.benchmarkReads() + " holders="
                    + level.getChunkSource().getLoadedChunksCount() + " used=" + (rt.totalMemory()-rt.freeMemory())
                    + " old=" + (OLD == null ? -1 : OLD.getUsage().getUsed()));
            try {
                ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class)
                        .dumpHeap("mk5-live.hprof", true);
                System.out.println("[MK5-HEAP] live=" + (rt.totalMemory()-rt.freeMemory()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        if (engine != null && engine.hasFailed())
            throw new IllegalStateException("MK5 failed");
        if (engine != null && nuke.isRemoved() && end == 0) {
            try {
                Files.writeString(Path.of("carved.csv"), engine.benchmarkChunks());
                exported = true;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            engine = null;
        }
        if (nuke != null && nuke.isRemoved() && rain == 0 && end == 0) {
            end = now;
            mark("settled");
        }
        if (REVISIT && end != 0) {
            long seconds = (now-end)/1_000_000_000L;
            if ((!sampledSky && seconds >= 30) || (!sampledReturn && seconds >= 135)) {
                String stage = sampledSky ? "return" : "settled";
                sampledReturn = sampledSky;
                sampledSky = true;
                var tracked = new java.util.HashSet<Long>();
                for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) {
                    var cp = new net.minecraft.world.level.ChunkPos(x, z);
                    if (level.getChunkSource().chunkMap.getPlayers(cp, false).contains(player)) tracked.add(cp.toLong());
                }
                auditSky(level, stage + "-server", tracked);
                Minecraft client = Minecraft.getInstance();
                client.execute(() -> {
                    if (client.level != null) auditSky(client.level, stage + "-client", tracked);
                });
            }
            if (move == 0 && seconds >= 60) {
                player.connection.teleport(647.5, 265, -85.5, 90, 20);
                mark("away");
                move++;
            } else if (move == 1 && seconds >= 95) {
                player.connection.teleport(7.5, 265, -85.5, 0, 55);
                mark("return");
                move++;
            }
        }
        if (WARM ? Files.exists(STOP) : end != 0 && now-end >= (REVISIT ? 155 : Boolean.getBoolean("hbm.craterAuto") ? 75 : 60)*1_000_000_000L) {
            done = true;
            mark("stop");
            ticks.close();
            frames.close();
            Minecraft mc = Minecraft.getInstance();
            mc.execute(mc::stop);
        }
    }
}

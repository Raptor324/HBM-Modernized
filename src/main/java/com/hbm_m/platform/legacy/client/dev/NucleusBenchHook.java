package com.hbm_m.platform.legacy.client.dev;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.hbm_m.client.render.BenchCounters;
import com.hbm_m.client.stress.NucleusStressManager;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.legacy.client.RecordingBufferSource;
import com.hbm_m.platform.legacy.client.nucleus.NucleusInstancing26;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Entwickler-Messung für Nucleus auf 26.x, nur mit {@code HBM_NUCLEUS_BENCH=<szene>[;<szene>...]}.
 * Eine Szene ist {@code <anzahl>:<modell>[:anim]}, z. B. {@code 1000:press;500:advanced_assembly_machine:anim}.
 *
 * <p>Öffnet die Welt {@code HBM_NUCLEUS_BENCH_WORLD} (Standard "hbm_bench"), stellt die Maschinen über
 * {@link NucleusStressManager} als Würfel auf und setzt den Spieler fliegend schräg davor. Gemessen wird im
 * Wechsel: je Runde jede Variante aus {@code HBM_NUCLEUS_BENCH_VARIANTS} (Standard {@code off,on}) für
 * {@code HBM_NUCLEUS_BENCH_SECONDS} Sekunden, {@code HBM_NUCLEUS_BENCH_ROUNDS} Runden lang. Fremde Last auf
 * dem Rechner trifft damit alle Varianten gleich. Danach werden die Maschinen entfernt und dieselbe Ansicht leer
 * gemessen ({@code leer}); die Differenz dazu ist das, was die Maschinen wirklich kosten.
 *
 * <p>{@code HBM_NUCLEUS_BENCH=survey[:<teil des namens>]}: Durchsicht statt Messung. Jeder Maschinentyp steht einmal
 * allein vor der Kamera; festgehalten werden je ein Bild ohne und mit Instancing sowie die Zahl der Bauteile auf dem
 * schnellen und dem langsamen Weg, zuletzt auch mit laufender Animation.
 *
 * <p>Ergebnis ins Log und nach {@code logs/nucleus_bench.txt}, danach beendet sich das Spiel.
 */
public final class NucleusBenchHook {

    private static final String SPEC = System.getenv("HBM_NUCLEUS_BENCH");
    private static final String WORLD = envOr("HBM_NUCLEUS_BENCH_WORLD", "hbm_bench");
    private static final int SECONDS = Integer.parseInt(envOr("HBM_NUCLEUS_BENCH_SECONDS", "6"));
    private static final int ROUNDS = Integer.parseInt(envOr("HBM_NUCLEUS_BENCH_ROUNDS", "3"));
    private static final String[] VARIANTS = envOr("HBM_NUCLEUS_BENCH_VARIANTS", "off,on").split(",");
    private static final String LABEL = envOr("HBM_NUCLEUS_BENCH_LABEL", "");
    /** Vorlauf nach jedem Wechsel, der nicht zählt (Meshes hochladen, Puffer einschwingen). */
    private static final int SETTLE_TICKS = 20;
    private static final Pattern SPACING = Pattern.compile("spacing ([0-9.]+)");

    private enum Phase { WAIT_TITLE, LOADING, SETTLE, SPAWNING, WARMUP, SLICE, CLEARING, EMPTY, SURVEY, DONE }

    private record Scene(int count, String model, boolean anim) {
        /** {@code 100:@glyphid}: regungslose Mobs statt Maschinen. */
        boolean mobs() {
            return model.startsWith("hbm_m:@");
        }
    }

    private record Vec(double x, double y, double z) {}

    /** Gesammelte Werte einer Variante über alle Runden. */
    private static final class Samples {
        long[] frameNs = new long[1 << 14];
        int frames;
        long wallNs, cpuNs, allocBytes, bers;
        int instances, draws, objects;
        long triangles;
        double gpuMs;
        int gpuSlices;
        final long[] counters = new long[BenchCounters.NAMES.length];

        void add(long ns) {
            if (frames == frameNs.length) frameNs = Arrays.copyOf(frameNs, frames * 2);
            frameNs[frames++] = ns;
        }

        double mean() {
            return frames == 0 ? 0.0D : wallNs / 1.0e6D / frames;
        }
    }

    private static final Vec START = new Vec(0.5D, 190.0D, 0.5D);
    /** Kameraposition; wird ab SETTLE jeden Tick gesetzt, damit alle Varianten exakt dasselbe Bild sehen. */
    private static Vec camera = START;

    private static Phase phase = Phase.WAIT_TITLE;
    private static int ticks;
    private static boolean listening;
    private static final List<Scene> scenes = new ArrayList<>();
    private static int sceneIndex;
    private static int slice;
    private static double spacing = 5.0D;
    private static Samples[] samples;
    private static Samples empty;
    private static Samples current;

    private static long lastFrameNs, sliceWall, sliceCpu, sliceAlloc, sliceBers;
    private static long[] sliceCounters;

    private NucleusBenchHook() {}

    public static boolean enabled() {
        return SPEC != null && !SPEC.isBlank();
    }

    public static void tick(Minecraft mc) {
        if (ContentCheck.enabled()) {
            ContentCheck.tick(mc);
            return;
        }
        if (!enabled() || phase == Phase.DONE) return;
        if (!listening) {
            listening = true;
            parseSpec();
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> onFrame());
        }
        ticks++;
        // Fenster ohne Fokus: kein Pausemenü und keine Inaktivitäts-Drosselung während der Messung.
        if (phase != Phase.WAIT_TITLE && mc.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen) {
            mc.gui.setScreen(null);
        }
        if (phase.ordinal() >= Phase.SETTLE.ordinal()) hold(mc);
        Scene scene = scenes.get(Math.min(sceneIndex, scenes.size() - 1));
        switch (phase) {
            case WAIT_TITLE -> {
                // Hinweis-Bildschirm mit Ladewarnungen (NeoForge) weiterklicken, sonst wartet die Messung ewig.
                if (ticks > 40 && mc.gui.screen() instanceof net.neoforged.neoforge.client.gui.LoadingErrorScreen warnings) {
                    warnings.onClose();
                    if (mc.gui.screen() == warnings) mc.gui.setScreen(new TitleScreen());
                }
                if (mc.level == null && ticks > 40 && mc.gui.screen() instanceof TitleScreen) {
                    mc.options.framerateLimit().set(260);
                    mc.options.enableVsync().set(false);
                    mc.options.pauseOnLostFocus = false; // Wolken ziehen durchs Bild und stören den Vergleich.
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
                    log("Welt '" + WORLD + "', " + scenes + ", Backend " + backend());
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> {});
                    next(Phase.LOADING);
                }
            }
            case SURVEY -> surveyTick(mc, scene);
            case LOADING -> {
                if (mc.player != null && mc.level != null && mc.gui.screen() == null) next(Phase.SETTLE);
            }
            case SETTLE -> {
                // Feste Stelle in der Luft: jeder Lauf sieht dieselbe Szene, kein Gelände davor.
                if (ticks == 2) fly(mc, START);
                if (ticks >= 100 && serverAt(mc, START)
                        && mc.level.hasChunk(0, 0) && mc.level.hasChunk(-2, -2) && mc.level.hasChunk(2, 2)) {
                    if (survey) {
                        logChunkModels(mc);
                        next(Phase.SURVEY);
                        return;
                    }
                    if (scene.mobs()) {
                        summon(mc, scene);
                        spacing = 3.0D;
                        next(Phase.SPAWNING);
                        return;
                    }
                    String message = NucleusStressManager.spawn(mc, scene.count(), scene.model(), null, null).getString();
                    log(message);
                    Matcher m = SPACING.matcher(message);
                    spacing = m.find() ? Double.parseDouble(m.group(1)) : 5.0D;
                    next(Phase.SPAWNING);
                }
            }
            case SPAWNING -> {
                if (ticks >= 100 && (scene.mobs() || NucleusStressManager.placedCount() >= scene.count())) {
                    if (scene.anim()) NucleusStressManager.animsOn(mc);
                    double side = Math.ceil(Math.cbrt(scene.count())) * spacing;
                    Vec view = new Vec(START.x(), START.y() + side * 0.8D, START.z() - side * 0.5D - 8.0D - side * 0.35D);
                    if (scene.mobs()) camera = view; // fly() räumt die Mobs weg
                    if (scene.mobs()) moveServerPlayer(mc, view);
                    else fly(mc, view);
                    next(Phase.WARMUP);
                }
            }
            case WARMUP -> {
                if (ticks >= 100 && serverAt(mc, camera)) {
                    samples = new Samples[VARIANTS.length];
                    for (int i = 0; i < samples.length; i++) samples[i] = new Samples();
                    slice = -VARIANTS.length;
                    apply(VARIANTS[0]);
                    next(Phase.SLICE);
                }
            }
            case SLICE -> {
                // Negative Nummern: Aufwärmrunde, zählt nicht. Danach jede zweite Runde in umgekehrter Reihenfolge.
                Samples s = slice < 0 ? new Samples() : samples[variantOf(slice)];
                if (ticks == SETTLE_TICKS) {
                    begin(s);
                } else if (ticks >= SETTLE_TICKS + SECONDS * 20) {
                    end();
                    if (slice >= 0 && slice < VARIANTS.length) screenshot(mc, scene, VARIANTS[variantOf(slice)]);
                    slice++;
                    if (slice >= ROUNDS * VARIANTS.length) {
                        if (scene.mobs()) fly(mc, camera);
                        else NucleusStressManager.clear(mc);
                        next(Phase.CLEARING);
                    } else {
                        apply(VARIANTS[variantOf(slice)]);
                        next(Phase.SLICE);
                    }
                }
            }
            case CLEARING -> {
                if (ticks >= 200 + scene.count() / 50) {
                    empty = new Samples();
                    next(Phase.EMPTY);
                }
            }
            case EMPTY -> {
                if (ticks == SETTLE_TICKS) {
                    begin(empty);
                } else if (ticks >= SETTLE_TICKS + SECONDS * 20) {
                    end();
                    report(mc, scene);
                    camera = START;
                    if (++sceneIndex < scenes.size()) {
                        next(Phase.SETTLE);
                    } else {
                        next(Phase.DONE);
                        mc.stop();
                    }
                }
            }
            default -> {}
        }
    }

    /** Nach dem Aufbau rechnet das Spiel noch am Licht; zu kurz gewartet sieht "off" dunkler aus als der Rest. */
    private static final int SURVEY_SETTLE = Integer.parseInt(envOr("HBM_NUCLEUS_BENCH_SETTLE", "24"));
    /** Mindestbreite des Bildausschnitts, für Modelle, die viel grösser sind als ihr Block (Sojus-Rakete). */
    private static final double SURVEY_MIN_VIEW = Double.parseDouble(envOr("HBM_NUCLEUS_BENCH_VIEW", "0"));
    /** Glyphiden sammeln sich in der Testwelt an und verfälschen sonst jede spätere Szene. */
    private static final boolean KEEP_MOBS = "1".equals(System.getenv("HBM_NUCLEUS_BENCH_MOBS"));
    private static boolean survey;
    /** Ab hier zählen die Ticks des laufenden Abschnitts der Durchsicht. */
    private static int surveyStep;
    private static final StringBuilder surveyLine = new StringBuilder();

    private static void surveyTick(Minecraft mc, Scene scene) {
        // Mit ONLY_CHUNK zeigt das dritte Bild (anim), was das fertig gebaute Weltmesh allein zeichnet.
        if (ONLY_CHUNK && ticks == 1 && (surveyStep == 3 || surveyStep == 4)) swapRenderers(mc);
        // Radare ab dem zweiten Bild mit Strom: "on" und "anim" zeigen dann zwei verschiedene Schüsselwinkel.
        if (ticks == 1 && surveyStep == 2) powerRadars(mc);
        switch (surveyStep) {
            case 0 -> { // Aufbauen
                if (ticks == 1) {
                    camera = START;
                    hold(mc);
                    String message = NucleusStressManager.spawn(mc, 1, scene.model(), null, null).getString();
                    Matcher m = SPACING.matcher(message);
                    spacing = m.find() ? Double.parseDouble(m.group(1)) : 5.0D;
                    surveyLine.setLength(0);
                    surveyLine.append(scene.model()).append(" breite=").append((int) spacing);
                } else if (ticks >= 12 && NucleusStressManager.placedCount() >= 1) {
                    double view = Math.max(SURVEY_MIN_VIEW, Math.min(spacing, 80.0D)); // Grosses läge sonst hinter der Sichtweite
                    camera = new Vec(START.x(), START.y() + view * 0.7D + 0.5D, START.z() - view * 1.15D - 2.0D);
                    apply("off");
                    surveyNext();
                } else if (ticks > 100) {
                    log("Durchsicht: " + surveyLine + " NICHT PLATZIERBAR");
                    surveyDone(mc);
                }
            }
            case 1 -> surveySlice(mc, scene, "off", SURVEY_SETTLE, "on");
            case 2 -> surveySlice(mc, scene, "on", 14, "anim");
            case 3 -> surveySlice(mc, scene, "anim", 24, "on");
            case 4 -> {
                if (ticks == 1) {
                    log("Durchsicht: " + surveyLine);
                    if (ONLY_CHUNK) logPlaced(mc);
                    NucleusStressManager.clear(mc);
                } else if (ticks >= 12) {
                    surveyDone(mc);
                }
            }
            default -> {}
        }
    }

    private static void surveySlice(Minecraft mc, Scene scene, String variant, int settle, String following) {
        if (ticks == settle) {
            begin(new Samples());
        } else if (ticks == settle + 8) {
            Samples s = current;
            end();
            double n = Math.max(s.frames, 1);
            surveyLine.append(" | ").append(variant);
            for (int i = 0; i < s.counters.length; i++) {
                String name = BenchCounters.NAMES[i];
                if (s.counters[i] != 0L && (name.endsWith("Parts") || name.startsWith("replay") || name.equals("noModel"))) {
                    surveyLine.append(' ').append(name).append('=').append(String.format(Locale.ROOT, "%.1f", s.counters[i] / n));
                }
            }
            if (scene.toString().contains("radar")) logRadars(mc, variant);
            screenshot(mc, scene, variant);
            apply(following);
            if (following.equals("anim")) NucleusStressManager.animsOn(mc);
            surveyNext();
        }
    }

    private static void surveyNext() {
        surveyStep++;
        ticks = 0;
    }

    private static void surveyDone(Minecraft mc) {
        NucleusStressManager.animsOff(mc);
        surveyStep = 0;
        ticks = 0;
        if (++sceneIndex >= scenes.size()) {
            next(Phase.DONE);
            mc.stop();
        }
    }

    private static int variantOf(int slice) {
        int n = VARIANTS.length;
        int i = Math.floorMod(slice, n);
        return Math.floorMod(Math.floorDiv(slice, n), 2) == 0 ? i : n - 1 - i;
    }

    /** Kamera festhalten: Ort, Blick und Schwebezustand jeden Tick. */
    private static void hold(Minecraft mc) {
        if (mc.player == null) return;
        mc.player.getAbilities().flying = true;
        mc.player.noPhysics = true;
        mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        mc.player.setPos(camera.x(), camera.y(), camera.z());
        mc.player.setYRot(0.0F);
        mc.player.setXRot(28.0F);
    }

    /** Der Server hat den Spieler wirklich dort (sonst lädt er die falschen Chunks). */
    private static boolean serverAt(Minecraft mc, Vec at) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return false;
        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
        return sp != null && sp.distanceToSqr(at.x(), at.y(), at.z()) < 4.0D;
    }

    private static void apply(String variant) {
        NucleusInstancing26.setEnabled(!variant.equals("off"));
    }

    private static void begin(Samples s) {
        current = s;
        lastFrameNs = 0L;
        sliceWall = System.nanoTime();
        sliceCpu = cpu();
        sliceAlloc = allocated();
        sliceBers = RecordingBufferSource.berSubmits;
        sliceCounters = BenchCounters.snapshot();
        NucleusInstancing26.takeGpuMillis();
    }

    private static void end() {
        Samples s = current;
        current = null;
        if (s == null) return;
        s.wallNs += System.nanoTime() - sliceWall;
        s.cpuNs += cpu() - sliceCpu;
        s.allocBytes += allocated() - sliceAlloc;
        s.bers += RecordingBufferSource.berSubmits - sliceBers;
        s.instances = NucleusInstancing26.lastInstances();
        s.draws = NucleusInstancing26.lastDraws();
        s.triangles = NucleusInstancing26.lastTriangles();
        s.gpuMs += NucleusInstancing26.takeGpuMillis();
        s.gpuSlices++;
        s.objects = com.hbm_m.platform.legacy.client.nucleus.ObjInstancing26.lastInstances();
        long[] now = BenchCounters.snapshot();
        for (int i = 0; i < now.length; i++) s.counters[i] += now[i] - sliceCounters[i];
    }

    private static void onFrame() {
        Samples s = current;
        if (s == null) return;
        long now = System.nanoTime();
        if (lastFrameNs != 0L) s.add(now - lastFrameNs);
        lastFrameNs = now;
    }

    /** CPU-Zeit des Render-Threads; unabhängig davon, wie lange auf die Grafikkarte gewartet wird. */
    private static long cpu() {
        return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    private static long allocated() {
        return ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean
                ? bean.getCurrentThreadAllocatedBytes() : 0L;
    }

    private static void fly(Minecraft mc, Vec to) {
        camera = to;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp == null) return;
            sp.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            var source = server.createCommandSourceStack().withSuppressedOutput();
            for (String cmd : new String[] {"time set noon", "weather clear", "gamerule minecraft:advance_time false",
                    "gamerule minecraft:advance_weather false", "gamerule minecraft:spawn_mobs false",
                    KEEP_MOBS ? "list" : "kill @e[type=!minecraft:player]"}) {
                server.getCommands().performPrefixedCommand(source, cmd);
            }
            sp.getAbilities().mayfly = true;
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            sp.teleportTo(to.x(), to.y(), to.z());
        });
    }

    private static void moveServerPlayer(Minecraft mc, Vec to) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp != null) sp.teleportTo(to.x(), to.y(), to.z());
        });
    }

    /** Mobs im Würfelraster wie {@link NucleusStressManager}; jeder zweite Glyphid mit Befallsschicht. */
    private static void summon(Minecraft mc, Scene scene) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        String id = "hbm_m:" + scene.model().substring("hbm_m:@".length());
        int side = (int) Math.ceil(Math.cbrt(scene.count()));
        server.execute(() -> {
            var source = server.createCommandSourceStack().withSuppressedOutput();
            for (int i = 0; i < scene.count(); i++) {
                int x = i % side, z = i / side % side, y = i / side / side;
                server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT,
                        "summon %s %.1f %.1f %.1f {NoAI:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,subtype:%db}",
                        id, START.x() + (x - side / 2.0D) * 3.0D, START.y() + y * 3.0D, START.z() + (z - side / 2.0D) * 3.0D, i % 2));
            }
        });
    }

    private static void screenshot(Minecraft mc, Scene scene, String variant) {
        try {
            String name = "bench_" + LABEL + "_" + backend() + "_" + scene.model().replace(':', '-').replace("@", "") + "_" + variant + ".png";
            Files.deleteIfExists(mc.gameDirectory.toPath().resolve("screenshots").resolve(name));
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> {});
        } catch (IOException | RuntimeException e) {
            MainRegistry.LOGGER.warn("[HBM Bench] Screenshot fehlgeschlagen", e);
        }
    }

    private static void report(Minecraft mc, Scene scene) {
        StringBuilder out = new StringBuilder();
        double floor = empty.mean();
        double first = -1.0D;
        for (int i = 0; i < VARIANTS.length; i++) {
            double cost = samples[i].mean() - floor;
            if (i == 0) first = cost;
            out.append(line(scene, VARIANTS[i], samples[i])).append(String.format(Locale.ROOT,
                    " | Maschinen=%.3fms Faktor(Maschinen)=%.2f Faktor(FPS)=%.2f", cost, first / Math.max(cost, 1.0e-3D),
                    samples[0].mean() / Math.max(samples[i].mean(), 1.0e-6D))).append(System.lineSeparator());
        }
        out.append(line(scene, "leer", empty)).append(System.lineSeparator());
        for (String l : out.toString().split("\\R")) log(l);
        try {
            Path file = mc.gameDirectory.toPath().resolve("logs").resolve("nucleus_bench.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, out, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            MainRegistry.LOGGER.warn("[HBM Bench] Ergebnis nicht geschrieben", e);
        }
    }

    private static String line(Scene scene, String variant, Samples s) {
        long[] sorted = Arrays.copyOf(s.frameNs, s.frames);
        Arrays.sort(sorted);
        double n = Math.max(s.frames, 1);
        StringBuilder sb = new StringBuilder(String.format(Locale.ROOT,
                "%s %s %s %dx%s%s %s: fps=%.1f mean=%.3fms p50=%.2f p95=%.2f p99=%.2f cpu=%.3fms alloc=%.0fKB ber=%.0f inst=%d draws=%d obj=%d tris=%d gpu=%.3fms",
                java.time.LocalDateTime.now().withNano(0), backend(), LABEL, scene.count(), scene.model(),
                scene.anim() ? "+anim" : "", variant, s.frames / Math.max(s.wallNs / 1.0e9D, 1.0e-6D), s.mean(),
                pct(sorted, 0.50), pct(sorted, 0.95), pct(sorted, 0.99), s.cpuNs / 1.0e6D / n, s.allocBytes / 1024.0D / n,
                s.bers / n, s.instances, s.draws, s.objects, s.triangles, s.gpuMs / Math.max(s.gpuSlices, 1)));
        for (int i = 0; i < s.counters.length; i++) {
            if (s.counters[i] != 0L) {
                sb.append(' ').append(BenchCounters.NAMES[i]).append('=')
                        .append(String.format(Locale.ROOT, "%.0f", s.counters[i] / n));
            }
        }
        return sb.toString();
    }

    private static double pct(long[] sorted, double p) {
        if (sorted.length == 0) return 0.0D;
        return sorted[Math.min(sorted.length - 1, (int) Math.floor(p * sorted.length))] / 1.0e6D;
    }

    private static String backend() {
        GpuDevice device = RenderSystem.tryGetDevice();
        return device == null ? "?" : device.getDeviceInfo().backendName();
    }

    private static void parseSpec() {
        if (SPEC.startsWith("survey")) {
            survey = true;
            String filter = SPEC.contains(":") ? SPEC.substring(SPEC.indexOf(':') + 1) : "";
            for (String id : NucleusStressManager.machineModelIds()) {
                boolean wanted = filter.isEmpty();
                for (String f : filter.split(",")) wanted |= !f.isEmpty() && id.contains(f);
                if (wanted) scenes.add(new Scene(1, id, false));
            }
            return;
        }
        for (String part : SPEC.trim().split(";")) {
            String[] f = part.trim().split(":");
            if (f.length < 2) continue;
            scenes.add(new Scene(Integer.parseInt(f[0].trim()), "hbm_m:" + f[1].trim(), f.length > 2 && f[2].equals("anim")));
        }
        if (scenes.isEmpty()) scenes.add(new Scene(1000, "hbm_m:press", false));
    }

    /** {@code HBM_NUCLEUS_BENCH_ONLYCHUNK=1}: zu jeder gesetzten Maschine melden, was das Weltmesh von ihr zeichnet. */
    private static final boolean ONLY_CHUNK = "1".equals(System.getenv("HBM_NUCLEUS_BENCH_ONLYCHUNK"));

    /** Strom auf dem Server setzen; der gleicht den Client ab, sonst wäre die Energie nach wenigen Ticks wieder 0. */
    private static void powerRadars(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        int range = mc.options.getEffectiveRenderDistance();
        var center = mc.player.chunkPosition();
        List<net.minecraft.core.BlockPos> radars = new ArrayList<>();
        for (int x = -range; x <= range; x++) for (int z = -range; z <= range; z++) {
            for (var be : mc.level.getChunk(center.x() + x, center.z() + z).getBlockEntities().values()) {
                if (be instanceof com.hbm_m.blockentity.machines.MachineRadarBlockEntity) radars.add(be.getBlockPos());
            }
        }
        var dimension = mc.level.dimension();
        if (!radars.isEmpty()) server.execute(() -> {
            for (net.minecraft.core.BlockPos pos : radars) {
                if (server.getLevel(dimension).getBlockEntity(pos)
                        instanceof com.hbm_m.blockentity.machines.MachineRadarBlockEntity radar) {
                    radar.setEnergyStored(radar.getMaxEnergyStored());
                    log("Radar mit Strom: " + pos);
                }
            }
        });
    }

    private static void logRadars(Minecraft mc, String variant) {
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(mc.player.blockPosition().offset(-24, -24, -24), mc.player.blockPosition().offset(24, 24, 24))) {
            if (mc.level.getBlockEntity(pos) instanceof com.hbm_m.blockentity.machines.MachineRadarBlockEntity radar) {
                log("Radar " + variant + ": Energie=" + radar.getEnergyStored() + " aktiv=" + radar.isActive()
                        + " Uhr=" + com.hbm_m.client.render.FrameViewState.animTicks()
                        + " Spielzeit=" + mc.level.getGameTime());
            }
        }
    }

    private static Object otherRenderers = java.util.Map.of();

    /** Tauscht die Block-Entity-Renderer gegen eine leere Liste und beim nächsten Aufruf zurück. */
    private static void swapRenderers(Minecraft mc) {
        try {
            var dispatcher = mc.getBlockEntityRenderDispatcher();
            var field = dispatcher.getClass().getDeclaredField("renderers");
            field.setAccessible(true);
            Object current = field.get(dispatcher);
            field.set(dispatcher, otherRenderers);
            otherRenderers = current;
        } catch (ReflectiveOperationException e) {
            log("Renderer nicht abschaltbar: " + e);
        }
    }

    private static void logPlaced(Minecraft mc) {
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                if (!mc.level.hasChunk(x, z)) continue;
                for (var be : List.copyOf(mc.level.getChunk(x, z).getBlockEntities().values())) {
                    var state = mc.level.getBlockState(be.getBlockPos());
                    var model = mc.getModelManager().getBlockStateModelSet().get(state);
                    var parts = new ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>();
                    model.collectParts(mc.level, be.getBlockPos(), state, net.minecraft.util.RandomSource.create(42L), parts);
                    int quads = 0;
                    for (var part : parts) quads += part.getQuads(null).size();
                    log("Gesetzt: " + state + " " + be.getBlockPos().toShortString() + " " + state.getRenderShape() + " quads="
                            + quads + " " + model.getClass().getName());
                }
            }
        }
    }

    /** Welche Maschinen das Weltmesh zusätzlich zum Block-Entity-Renderer zeichnet (starr bzw. doppelt). */
    private static void logChunkModels(Minecraft mc) {
        for (Scene s : scenes) {
            net.minecraft.world.level.block.Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .getValue(net.minecraft.resources.Identifier.parse(s.model()));
            net.minecraft.world.level.block.state.BlockState state = block.defaultBlockState();
            if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) continue;
            net.minecraft.util.RandomSource rand = net.minecraft.util.RandomSource.create(42L);
            var parts = new ArrayList<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart>();
            mc.getModelManager().getBlockStateModelSet().get(state).collectParts(rand, parts);
            int quads = 0;
            for (var part : parts) {
                quads += part.getQuads(null).size();
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) quads += part.getQuads(d).size();
            }
            log("Weltmesh: " + s.model() + " quads=" + quads);
        }
    }

    private static void next(Phase p) {
        phase = p;
        ticks = 0;
    }

    private static void log(String msg) {
        MainRegistry.LOGGER.info("[HBM Bench] {}", msg);
    }

    private static String envOr(String key, String fallback) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? fallback : v;
    }
}

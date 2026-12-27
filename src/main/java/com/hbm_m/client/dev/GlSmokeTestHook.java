package com.hbm_m.client.dev;

import com.hbm_m.client.render.HardwareTierManager;
import com.hbm_m.client.render.shader.GlSamplerCompat;
import com.hbm_m.client.render.shader.RawHeadlampLight;
import com.hbm_m.client.render.shader.RawNukeCloudPass;
import com.hbm_m.client.render.shader.RawScreenSpaceLight;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.particle.nt.NukeTorex;
import com.hbm_m.particle.nt.ParticleEngineNT;
import com.hbm_m.powerarmor.PowerArmorClientState;
import dev.architectury.event.events.client.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLCapabilities;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Dev-only automated OpenGL smoke test covering machine batching/MDI, headlamp,
 * thermal vision, and nuclear explosion passes across GL 3.2 / 4.1 / 4.6 profiles.
 *
 * <p>Disabled by default (zero overhead). Enable with {@code -Dhbm.glSmokeTest=true}
 * (and optional {@code -Dhbm.glSmokeTestDir=<path>}). Stripped from production jars
 * by {@code ModPlatformPlugin}.</p>
 */
public final class GlSmokeTestHook {

    public static final boolean ENABLED = Boolean.getBoolean("hbm.glSmokeTest")
            || "true".equalsIgnoreCase(System.getenv("HBM_GL_SMOKE_TEST"));

    private static final String OUT_DIR_RAW = System.getProperty("hbm.glSmokeTestDir", "gl_smoke_test");
    private static final String PROFILE_NAME = System.getProperty("hbm.glSmokeTestProfile", "default");
    private static final int PLATFORM_Y = 120;

    private static boolean installed;
    private static int phase; // 0=title, 1=loading, 2=machines, 3=headlamp, 4=thermal, 5=nuke, 6=done
    private static int titleTicks;
    private static int phaseTicks;
    private static long startNanos;
    private static Path outDir;
    private static final List<String> REPORT = new ArrayList<>();
    private static int glErrorsMachines;
    private static int glErrorsHeadlamp;
    private static int glErrorsThermal;
    private static int glErrorsNuke;
    private static boolean cloudPassEverValid;
    private static int placedMachines;

    private GlSmokeTestHook() {}

    public static synchronized void install() {
        if (!ENABLED || installed) return;
        installed = true;
        startNanos = System.nanoTime();
        ClientTickEvent.CLIENT_POST.register(GlSmokeTestHook::onClientTick);
        log("installed profile=" + PROFILE_NAME + " outDir=" + OUT_DIR_RAW);
    }

    private static void onClientTick(Minecraft mc) {
        if (phase == 6) return;

        // Global safety timeout (4 minutes)
        if (System.nanoTime() - startNanos > 240_000_000_000L) {
            log("ERROR timeout exceeded in phase=" + phase);
            REPORT.add("TIMEOUT_PHASE=" + phase);
            finish(mc);
            return;
        }

        switch (phase) {
            case 0 -> {
                if (mc.screen instanceof TitleScreen) {
                    if (++titleTicks >= 20) {
                        recordGlContext();
                        log("creating fresh smoke-test world");
                        phase = 1;
                        phaseTicks = 0;
                        createSmokeWorld(mc);
                    }
                } else {
                    titleTicks = 0;
                }
            }
            case 1 -> {
                MinecraftServer server = mc.getSingleplayerServer();
                if (mc.level != null && mc.player != null && server != null) {
                    if (++phaseTicks >= 30) {
                        setupArena(mc, server);
                        sweepGlErrors();
                        phase = 2;
                        phaseTicks = 0;
                        log("entering stage 1: machines/batching/MDI");
                    }
                }
            }
            case 2 -> {
                // Stage 1: Machines (batching / MDI / HardwareTierManager)
                phaseTicks++;
                if (phaseTicks > 5) {
                    glErrorsMachines += sweepGlErrors();
                }
                if (phaseTicks == 35) {
                    grabShot(mc, "stage1_machines.png");
                    log("stage 1 done: placedMachines=" + placedMachines + " glErrors=" + glErrorsMachines
                            + " tier=" + HardwareTierManager.getActiveTier()
                            + " degraded=" + HardwareTierManager.isRuntimeDegraded());
                    //? if <26.1 {
                    MinecraftServer server = mc.getSingleplayerServer();
                    if (server != null) {
                        server.execute(() -> server.overworld().setDayTime(18000L));
                    }
                    //?}
                    phase = 3;
                    phaseTicks = 0;
                    log("entering stage 2: RawHeadlampLight");
                }
            }
            case 3 -> {
                // Stage 2: Headlamp
                phaseTicks++;
                if (mc.player != null) {
                    Vec3 eye = mc.player.getEyePosition(1.0F);
                    Vec3 look = mc.player.getLookAngle();
                    RawHeadlampLight.submitExternalLight(eye, look, 1.0F, 1.2F, 1.0F, 1.0F, 0.0F);
                }
                if (phaseTicks > 5) {
                    glErrorsHeadlamp += sweepGlErrors();
                }
                if (phaseTicks == 30) {
                    grabShot(mc, "stage2_headlamp.png");
                    log("stage 2 done: glErrors=" + glErrorsHeadlamp
                            + " headlampLatched=" + readStaticBoolean(RawHeadlampLight.class, "latched"));
                    PowerArmorClientState.activateThermal();
                    phase = 4;
                    phaseTicks = 0;
                    log("entering stage 3: RawThermalVision");
                }
            }
            case 4 -> {
                // Stage 3: Thermal Vision
                phaseTicks++;
                if (phaseTicks > 5) {
                    glErrorsThermal += sweepGlErrors();
                }
                if (phaseTicks == 25) {
                    grabShot(mc, "stage3_thermal.png");
                    PowerArmorClientState.deactivateThermal();
                    log("stage 3 done: glErrors=" + glErrorsThermal
                            + " thermalLatched=" + readThermalLatched());
                    if (mc.level != null) {
                        NukeTorex torex = new NukeTorex(mc.level, 0.5, PLATFORM_Y + 1.0, -32.0);
                        ParticleEngineNT.INSTANCE.add(torex);
                    }
                    phase = 5;
                    phaseTicks = 0;
                    log("entering stage 4: NukeTorex + RawNukeCloudPass + RawScreenSpaceLight");
                }
            }
            case 5 -> {
                // Stage 4: Nuclear explosion
                phaseTicks++;
                if (RawNukeCloudPass.hasValidOutput()) {
                    cloudPassEverValid = true;
                }
                if (phaseTicks > 5) {
                    glErrorsNuke += sweepGlErrors();
                }
                if (phaseTicks == 40) {
                    grabShot(mc, "stage4_nuke.png");
                    log("stage 4 done: glErrors=" + glErrorsNuke
                            + " screenSpaceLatched=" + RawScreenSpaceLight.isLatched()
                            + " cloudLatched=" + readStaticBoolean(RawNukeCloudPass.class, "latched")
                            + " cloudValid=" + cloudPassEverValid);
                    finish(mc);
                }
            }
        }
    }

    private static void recordGlContext() {
        try {
            outDir = Paths.get(OUT_DIR_RAW).toAbsolutePath();
            Files.createDirectories(outDir);
        } catch (IOException e) {
            log("ERROR creating outDir: " + e);
        }
        String vendor = safeGlString(GL11.GL_VENDOR);
        String renderer = safeGlString(GL11.GL_RENDERER);
        String version = safeGlString(GL11.GL_VERSION);
        String glsl = safeGlString(GL20.GL_SHADING_LANGUAGE_VERSION);
        GLCapabilities caps = GL.getCapabilities();
        HardwareTierManager.HardwareTier tier = HardwareTierManager.getActiveTier();
        String reason = HardwareTierManager.getDegradationReason();

        REPORT.add("PROFILE=" + PROFILE_NAME);
        REPORT.add("GL_VENDOR=" + vendor);
        REPORT.add("GL_RENDERER=" + renderer);
        REPORT.add("GL_VERSION=" + version);
        REPORT.add("GLSL_VERSION=" + glsl);
        REPORT.add("TIER=" + tier);
        REPORT.add("DEGRADATION_REASON=" + (reason == null ? "(none)" : reason));
        REPORT.add("SAMPLER_COMPAT=" + GlSamplerCompat.isSupported());
        if (caps != null) {
            REPORT.add("CAPS_GL33=" + caps.OpenGL33 + " CAPS_GL43=" + caps.OpenGL43 + " CAPS_GL45=" + caps.OpenGL45);
            REPORT.add("CAPS_ARB_SAMPLER=" + caps.GL_ARB_sampler_objects
                    + " CAPS_ARB_BARRIER=" + caps.GL_ARB_texture_barrier
                    + " CAPS_ARB_COPY_IMAGE=" + (caps.glCopyImageSubData != 0L));
        }
        for (String line : REPORT) {
            log(line);
        }
    }

    private static void createSmokeWorld(Minecraft mc) {
        String name = "GlSmokeTest_" + PROFILE_NAME.replaceAll("[^a-zA-Z0-9_-]", "_");
        WorldOptions options = new WorldOptions(1L, false, false);
        //? if >=26.1 {
        /*LevelSettings settings = new LevelSettings(name, GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
        *///?} else {
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false,
                Difficulty.PEACEFUL, true, new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
        //?}
        //? if forge {
        mc.createWorldOpenFlows().createFreshLevel(name, settings, options, WorldPresets::createNormalWorldDimensions);
        //?} else {
        /*mc.createWorldOpenFlows().createFreshLevel(name, settings, options, WorldPresets::createNormalWorldDimensions, mc.screen);
        *///?}
    }

    private static void setupArena(Minecraft mc, MinecraftServer server) {
        List<Block> machines = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof IMultiblockController) {
                var id = BuiltInRegistries.BLOCK.getKey(block);
                if ("hbm_m".equals(id.getNamespace())) {
                    machines.add(block);
                    log("machine[" + (machines.size() - 1) + "]=" + id);
                    if (machines.size() >= 9) break;
                }
            }
        }
        placedMachines = machines.size();

        server.execute(() -> {
            ServerLevel level = server.overworld();
            //? if <26.1 {
            // Daytime for stage 1 (machine shading check); switched to midnight for headlamp/thermal/nuke
            level.setDayTime(6000L);
            //?}
            for (int x = -18; x <= 18; x++) {
                for (int z = -42; z <= 32; z++) {
                    level.setBlock(new BlockPos(x, PLATFORM_Y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                }
            }
            for (int i = 0; i < machines.size(); i++) {
                int gx = (i % 3 - 1) * 9;
                int gz = -(i / 3) * 9;
                BlockPos pos = new BlockPos(gx, PLATFORM_Y + 1, gz);
                level.setBlock(pos, machines.get(i).defaultBlockState(), 3);
            }
            if (mc.player != null) {
                var sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (sp != null) {
                    sp.teleportTo(0.5, PLATFORM_Y + 8.0, 24.5);
                }
            }
        });
        if (mc.player != null) {
            mc.player.setYRot(180.0F);
            mc.player.setXRot(12.0F);
        }
    }

    private static void grabShot(Minecraft mc, String fileName) {
        if (outDir == null) return;
        //? if <26.1 {
        try {
            net.minecraft.client.Screenshot.grab(outDir.toFile(), fileName, mc.getMainRenderTarget(), msg -> {});
        } catch (Throwable t) {
            log("WARN screenshot failed (" + fileName + "): " + t);
        }
        //?}
    }

    private static int sweepGlErrors() {
        int count = 0;
        for (int i = 0; i < 16; i++) {
            int err = GL11.glGetError();
            if (err == GL11.GL_NO_ERROR) break;
            count++;
            log("GL_ERROR phase=" + phase + " code=0x" + Integer.toHexString(err));
        }
        return count;
    }

    private static boolean readStaticBoolean(Class<?> cls, String fieldName) {
        try {
            Field f = cls.getDeclaredField(fieldName);
            f.setAccessible(true);
            return f.getBoolean(null);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean readThermalLatched() {
        try {
            Class<?> cls = Class.forName("com.hbm_m.client.render.shader.RawThermalVision");
            return readStaticBoolean(cls, "latched");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String safeGlString(int name) {
        try {
            String s = GL11.glGetString(name);
            return s == null ? "(null)" : s;
        } catch (Throwable t) {
            return "(err: " + t + ")";
        }
    }

    private static void finish(Minecraft mc) {
        phase = 6;
        PowerArmorClientState.deactivateThermal();
        ParticleEngineNT.INSTANCE.clear();

        boolean headlampLatched = readStaticBoolean(RawHeadlampLight.class, "latched");
        boolean thermalLatched = readThermalLatched();
        boolean screenLatched = RawScreenSpaceLight.isLatched();
        boolean cloudLatched = readStaticBoolean(RawNukeCloudPass.class, "latched");
        boolean runtimeDegraded = HardwareTierManager.isRuntimeDegraded();

        REPORT.add("PLACED_MACHINES=" + placedMachines);
        REPORT.add("RUNTIME_DEGRADED=" + runtimeDegraded);
        REPORT.add("GL_ERRORS_MACHINES=" + glErrorsMachines);
        REPORT.add("GL_ERRORS_HEADLAMP=" + glErrorsHeadlamp);
        REPORT.add("GL_ERRORS_THERMAL=" + glErrorsThermal);
        REPORT.add("GL_ERRORS_NUKE=" + glErrorsNuke);
        REPORT.add("HEADLAMP_LATCHED=" + headlampLatched);
        REPORT.add("THERMAL_LATCHED=" + thermalLatched);
        REPORT.add("SCREENSPACE_LATCHED=" + screenLatched);
        REPORT.add("CLOUD_LATCHED=" + cloudLatched);
        REPORT.add("CLOUD_EVER_VALID=" + cloudPassEverValid);

        boolean pass = !headlampLatched && !thermalLatched && !screenLatched && !cloudLatched
                && !runtimeDegraded
                && glErrorsMachines == 0 && glErrorsHeadlamp == 0 && glErrorsThermal == 0 && glErrorsNuke == 0;
        REPORT.add("OVERALL=" + (pass ? "PASS" : "FAIL"));

        if (outDir != null) {
            Path reportFile = outDir.resolve("gl_smoke_report.txt");
            try (PrintWriter pw = new PrintWriter(Files.newBufferedWriter(reportFile, StandardCharsets.UTF_8))) {
                for (String line : REPORT) pw.println(line);
            } catch (IOException e) {
                log("ERROR writing report: " + e);
            }
        }
        log("FINISHED OVERALL=" + (pass ? "PASS" : "FAIL"));
        mc.stop();
    }

    private static void log(String msg) {
        MainRegistry.LOGGER.info("[GlSmokeTest] {}", msg);
    }
}

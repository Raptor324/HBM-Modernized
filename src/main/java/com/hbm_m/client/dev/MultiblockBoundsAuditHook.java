package com.hbm_m.client.dev;

import com.hbm_m.client.render.ClientRenderFlags;
import com.hbm_m.client.render.machine.MachineBer;
import com.hbm_m.config.ModClothConfig;
import com.hbm_m.interfaces.IMultiblockController;
import com.hbm_m.multiblock.MultiblockStructureHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.architectury.event.events.client.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Opt-in client-side autotest that compares real rendered model geometry (via a
 * bounds-capturing {@link MultiBufferSource}) against each multiblock's declared
 * {@link MultiblockStructureHelper#getLocalRenderBoundingBox(Direction)}.
 *
 * <p>Disabled by default (zero overhead). Enable with
 * {@code -Dhbm.multiblockAudit=true} or env {@code HBM_MULTIBLOCK_AUDIT=true}.
 *
 * <p>Options:
 * <ul>
 *   <li>{@code -Dhbm.multiblockAuditThreshold=0.5} — overshoot threshold in blocks</li>
 *   <li>{@code -Dhbm.multiblockAuditDir=multiblock_audit} — output directory for TSV report</li>
 *   <li>{@code -Dhbm.multiblockAuditFilter=<regex>} — optional regex on block registry ID</li>
 *   <li>{@code -Dhbm.multiblockAuditNamespaces=hbm_m} — comma-separated namespaces, or {@code *}</li>
 *   <li>{@code -Dhbm.multiblockAuditAllFacings=true} — test N/E/S/W instead of NORTH only</li>
 *   <li>{@code -Dhbm.multiblockAuditAllowlist=<path>} — optional file of {@code block_id [maxMargin]}</li>
 * </ul>
 */
public final class MultiblockBoundsAuditHook {

    public static final boolean ENABLED = Boolean.getBoolean("hbm.multiblockAudit")
            || "true".equalsIgnoreCase(System.getenv("HBM_MULTIBLOCK_AUDIT"));

    private static final double THRESHOLD = parseDouble("hbm.multiblockAuditThreshold", 0.5D);
    private static final boolean ALL_FACINGS =
            !"false".equalsIgnoreCase(System.getProperty("hbm.multiblockAuditAllFacings", "true"));
    private static final String FILTER_RAW = System.getProperty("hbm.multiblockAuditFilter", "");
    private static final String NAMESPACES_RAW = System.getProperty("hbm.multiblockAuditNamespaces", "hbm_m");
    private static final String OUT_DIR_RAW = System.getProperty("hbm.multiblockAuditDir", "multiblock_audit");
    private static final String ALLOWLIST_RAW = System.getProperty("hbm.multiblockAuditAllowlist", "");

    private static final BlockPos TEST_POS = new BlockPos(0, 200, 0);
    private static final int CASES_PER_TICK = 4;
    private static final Direction[] HORIZONTAL = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    private record AuditCase(ResourceLocation id, Block block, IMultiblockController controller,
                             DirectionProperty facingProp, Direction facing) {}

    private static boolean installed;
    private static int phase; // 0=title, 1=loading world, 2=auditing, 5=done
    private static int titleTicks;
    private static int waitTicks;
    private static int caseIndex;
    private static long startNanos;

    private static final List<AuditCase> CASES = new ArrayList<>();
    private static final Map<String, Double> ALLOWLIST = new HashMap<>();
    private static PrintWriter report;
    private static Path reportPath;

    private static int countOk;
    private static int countFlag;
    private static int countAllow;
    private static int countEmpty;
    private static int countSkipped;
    private static int countError;

    private MultiblockBoundsAuditHook() {}

    public static synchronized void install() {
        if (!ENABLED || installed) return;
        installed = true;
        startNanos = System.nanoTime();
        ClientTickEvent.CLIENT_POST.register(MultiblockBoundsAuditHook::onClientTick);
        log("installed threshold=" + THRESHOLD + " allFacings=" + ALL_FACINGS
                + " namespaces=" + NAMESPACES_RAW + " filter='" + FILTER_RAW + "'");
    }

    private static void onClientTick(Minecraft mc) {
        if (phase == 5) return;

        // Global safety timeout (10 minutes)
        if (System.nanoTime() - startNanos > 600_000_000_000L) {
            log("ERROR timeout exceeded, aborting");
            finish(mc);
            return;
        }

        switch (phase) {
            case 0 -> {
                if (mc.screen instanceof TitleScreen) {
                    if (++titleTicks >= 40) {
                        log("creating fresh superflat creative world");
                        phase = 1;
                        createAuditWorld(mc);
                    }
                } else {
                    titleTicks = 0;
                }
            }
            case 1 -> {
                MinecraftServer server = mc.getSingleplayerServer();
                if (mc.level != null && mc.player != null && server != null) {
                    waitTicks++;
                    if (waitTicks >= 40) {
                        waitTicks = 0;
                        prepareAudit(mc, server);
                    }
                }
            }
            case 2 -> runBatch(mc);
        }
    }

    private static void createAuditWorld(Minecraft mc) {
        String name = "MultiblockBoundsAudit";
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

    private static void prepareAudit(Minecraft mc, MinecraftServer server) {
        loadAllowlist();
        CASES.clear();

        Pattern filter = FILTER_RAW.isEmpty() ? null : Pattern.compile(FILTER_RAW);
        boolean allNs = "*".equals(NAMESPACES_RAW.trim());
        Set<String> allowedNs = new HashSet<>();
        if (!allNs) {
            Arrays.stream(NAMESPACES_RAW.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(allowedNs::add);
        }

        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof IMultiblockController controller)) continue;
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!allNs && !allowedNs.contains(id.getNamespace())) continue;
            if (filter != null && !filter.matcher(id.toString()).find()) continue;

            BlockState def = block.defaultBlockState();
            DirectionProperty facingProp = null;
            if (def.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                facingProp = BlockStateProperties.HORIZONTAL_FACING;
            } else if (def.hasProperty(BlockStateProperties.FACING)) {
                facingProp = BlockStateProperties.FACING;
            }

            if (facingProp != null && ALL_FACINGS) {
                for (Direction d : HORIZONTAL) {
                    if (facingProp.getPossibleValues().contains(d)) {
                        CASES.add(new AuditCase(id, block, controller, facingProp, d));
                    }
                }
            } else {
                Direction d = (facingProp != null && def.hasProperty(facingProp))
                        ? def.getValue(facingProp)
                        : Direction.NORTH;
                CASES.add(new AuditCase(id, block, controller, facingProp, d));
            }
        }

        CASES.sort(Comparator.comparing((AuditCase c) -> c.id.toString())
                .thenComparing(c -> c.facing.getName()));

        try {
            Path outDir = Paths.get(OUT_DIR_RAW).toAbsolutePath();
            Files.createDirectories(outDir);
            reportPath = outDir.resolve("multiblock_audit.tsv");
            report = new PrintWriter(Files.newBufferedWriter(reportPath, StandardCharsets.UTF_8));
            report.println("block_id\tfacing\tstatus\tmax_over\tov_minX\tov_maxX\tov_minY\tov_maxY\tov_minZ\tov_maxZ"
                    + "\texp_min\texp_max\tact_min\tact_max\tvertices\tnote");
        } catch (IOException e) {
            log("ERROR failed to open report: " + e);
            finish(mc);
            return;
        }

        // Teleport player right next to TEST_POS looking directly at it so distance/frustum checks pass.
        server.execute(() -> {
            ServerLevel level = server.overworld();
            level.getChunk(TEST_POS);
            if (mc.player != null) {
                var sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (sp != null) {
                    sp.teleportTo(TEST_POS.getX() + 0.5, TEST_POS.getY() + 1.0, TEST_POS.getZ() + 8.5);
                }
            }
        });
        if (mc.player != null) {
            mc.player.setYRot(180.0f);
            mc.player.setXRot(0.0f);
        }

        log("prepared cases=" + CASES.size() + " report=" + reportPath);
        caseIndex = 0;
        phase = 2;
    }

    private static void runBatch(Minecraft mc) {
        if (mc.level == null) {
            finish(mc);
            return;
        }
        // Ensure chunk at TEST_POS is loaded on client.
        if (mc.level.getChunkSource().getChunkNow(TEST_POS.getX() >> 4, TEST_POS.getZ() >> 4) == null) {
            if (++waitTicks > 200) {
                log("ERROR chunk at TEST_POS never loaded on client");
                finish(mc);
            }
            return;
        }
        for (int i = 0; i < CASES_PER_TICK && caseIndex < CASES.size(); i++) {
            measureCase(mc, CASES.get(caseIndex));
            caseIndex++;
        }
        if (caseIndex >= CASES.size()) {
            finish(mc);
        }
    }

    private static void measureCase(Minecraft mc, AuditCase c) {
        if (!(c.block instanceof EntityBlock entityBlock)) {
            writeRow(c, "NO_BE", 0, 0, 0, 0, 0, 0, 0, null, null, 0, "block is not EntityBlock");
            countSkipped++;
            return;
        }

        BlockState state = c.block.defaultBlockState();
        if (c.facingProp != null && c.facingProp.getPossibleValues().contains(c.facing)) {
            state = state.setValue(c.facingProp, c.facing);
        }

        MultiblockStructureHelper helper;
        AABB expected;
        try {
            helper = c.controller.getStructureHelper();
            if (helper == null) {
                writeRow(c, "NO_HELPER", 0, 0, 0, 0, 0, 0, 0, null, null, 0, "getStructureHelper returned null");
                countSkipped++;
                return;
            }
            expected = helper.getLocalRenderBoundingBox(c.facing);
        } catch (Throwable t) {
            writeRow(c, "ERROR", 0, 0, 0, 0, 0, 0, 0, null, null, 0, "helper error: " + sanitize(t.toString()));
            countError++;
            return;
        }

        //? if >=26.1 {
        /*writeRow(c, "UNSUPPORTED_26", 0, 0, 0, 0, 0, 0, 0, expected, null, 0,
                "direct BER render capture not implemented for 26.x RenderState pipeline");
        countSkipped++;
        return;
        *///?} else {
        BlockEntity be;
        try {
            mc.level.setBlock(TEST_POS, state, 0);
            be = entityBlock.newBlockEntity(TEST_POS, state);
            if (be == null) {
                writeRow(c, "NO_BE", 0, 0, 0, 0, 0, 0, 0, expected, null, 0, "newBlockEntity returned null");
                countSkipped++;
                return;
            }
            be.setLevel(mc.level);
            mc.level.setBlockEntity(be);
        } catch (Throwable t) {
            writeRow(c, "ERROR", 0, 0, 0, 0, 0, 0, 0, expected, null, 0, "setup error: " + sanitize(t.toString()));
            countError++;
            cleanupClientTestPos(mc);
            return;
        }

        try {
            @SuppressWarnings("unchecked")
            BlockEntityRenderer<BlockEntity> renderer = (BlockEntityRenderer<BlockEntity>)
                    mc.getBlockEntityRenderDispatcher().getRenderer(be);
            if (renderer == null) {
                writeRow(c, "NO_BER", 0, 0, 0, 0, 0, 0, 0, expected, null, 0, "no BlockEntityRenderer");
                countSkipped++;
                return;
            }

            BoundsCaptureSource capture = new BoundsCaptureSource();
            ModClothConfig cfg = ModClothConfig.get();
            boolean prevVanilla = cfg.forceVanillaImmediatePath;
            try {
                cfg.forceVanillaImmediatePath = true;
                ClientRenderFlags.onFrameStart();
                // First pass lazily compiles part geometry if needed; second pass guarantees emit if first was warm-up.
                for (int attempt = 0; attempt < 2 && capture.vertices == 0; attempt++) {
                    PoseStack pose = new PoseStack();
                    if (renderer instanceof MachineBer<?> mb) {
                        mb.collectRender(be, 0.0f, pose, capture, LightTexture.FULL_BRIGHT, false);
                    } else {
                        renderer.render(be, 0.0f, pose, capture, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    }
                }
            } catch (Throwable t) {
                writeRow(c, "ERROR", 0, 0, 0, 0, 0, 0, 0, expected, null, capture.vertices,
                        "render error: " + sanitize(t.toString()));
                countError++;
                return;
            } finally {
                cfg.forceVanillaImmediatePath = prevVanilla;
                ClientRenderFlags.onFrameStart();
            }

            if (capture.vertices == 0) {
                writeRow(c, "EMPTY", 0, 0, 0, 0, 0, 0, 0, expected, null, 0, "0 vertices captured");
                countEmpty++;
                return;
            }

            AABB actual = new AABB(capture.minX, capture.minY, capture.minZ,
                    capture.maxX, capture.maxY, capture.maxZ);
            double ovMinX = Math.max(0.0D, expected.minX - actual.minX);
            double ovMaxX = Math.max(0.0D, actual.maxX - expected.maxX);
            double ovMinY = Math.max(0.0D, expected.minY - actual.minY);
            double ovMaxY = Math.max(0.0D, actual.maxY - expected.maxY);
            double ovMinZ = Math.max(0.0D, expected.minZ - actual.minZ);
            double ovMaxZ = Math.max(0.0D, actual.maxZ - expected.maxZ);

            double maxOver = Math.max(Math.max(Math.max(ovMinX, ovMaxX), Math.max(ovMinY, ovMaxY)),
                    Math.max(ovMinZ, ovMaxZ));

            Double allowed = ALLOWLIST.get(c.id.toString());
            String status;
            String note = "";
            if (maxOver > THRESHOLD) {
                if (allowed != null && maxOver <= allowed) {
                    status = "ALLOW";
                    note = String.format(Locale.ROOT, "allowlist=%.2f", allowed);
                    countAllow++;
                } else {
                    status = "FLAG";
                    note = allowed != null
                            ? String.format(Locale.ROOT, "exceeds allowlist=%.2f", allowed)
                            : "overshoot";
                    countFlag++;
                    log(String.format(Locale.ROOT,
                            "FLAG %s facing=%s maxOver=%.3f (minX=%.2f maxX=%.2f minY=%.2f maxY=%.2f minZ=%.2f maxZ=%.2f)",
                            c.id, c.facing.getName(), maxOver, ovMinX, ovMaxX, ovMinY, ovMaxY, ovMinZ, ovMaxZ));
                }
            } else {
                status = "OK";
                countOk++;
            }

            writeRow(c, status, maxOver, ovMinX, ovMaxX, ovMinY, ovMaxY, ovMinZ, ovMaxZ,
                    expected, actual, capture.vertices, note);
        } finally {
            cleanupClientTestPos(mc);
        }
        //?}
    }

    private static void cleanupClientTestPos(Minecraft mc) {
        if (mc.level == null) return;
        try {
            mc.level.removeBlockEntity(TEST_POS);
            mc.level.setBlock(TEST_POS, Blocks.AIR.defaultBlockState(), 0);
        } catch (Throwable ignored) {
        }
    }

    private static void finish(Minecraft mc) {
        phase = 5;
        if (report != null) {
            report.flush();
            report.close();
            report = null;
        }
        log(String.format(Locale.ROOT,
                "summary total=%d ok=%d flag=%d allow=%d empty=%d skipped=%d error=%d report=%s",
                CASES.size(), countOk, countFlag, countAllow, countEmpty, countSkipped, countError, reportPath));
        log("stop");
        mc.stop();
    }

    private static void loadAllowlist() {
        ALLOWLIST.clear();
        if (ALLOWLIST_RAW.isEmpty()) return;
        Path path = Paths.get(ALLOWLIST_RAW);
        if (!Files.isRegularFile(path)) {
            log("allowlist not found: " + path);
            return;
        }
        try {
            for (String raw : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split("\\s+");
                String id = parts[0];
                double margin = parts.length >= 2 ? Double.parseDouble(parts[1]) : Double.POSITIVE_INFINITY;
                ALLOWLIST.put(id, margin);
            }
            log("loaded allowlist entries=" + ALLOWLIST.size());
        } catch (IOException | NumberFormatException e) {
            log("WARN failed reading allowlist: " + e);
        }
    }

    private static void writeRow(AuditCase c, String status, double maxOver,
                                 double ovMinX, double ovMaxX, double ovMinY, double ovMaxY,
                                 double ovMinZ, double ovMaxZ, AABB expected, AABB actual,
                                 int vertices, String note) {
        if (report == null) return;
        String expMin = expected == null ? "-" : fmtVec(expected.minX, expected.minY, expected.minZ);
        String expMax = expected == null ? "-" : fmtVec(expected.maxX, expected.maxY, expected.maxZ);
        String actMin = actual == null ? "-" : fmtVec(actual.minX, actual.minY, actual.minZ);
        String actMax = actual == null ? "-" : fmtVec(actual.maxX, actual.maxY, actual.maxZ);
        report.printf(Locale.ROOT,
                "%s\t%s\t%s\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f\t%s\t%s\t%s\t%s\t%d\t%s%n",
                c.id, c.facing.getName(), status, maxOver,
                ovMinX, ovMaxX, ovMinY, ovMaxY, ovMinZ, ovMaxZ,
                expMin, expMax, actMin, actMax, vertices, note);
        report.flush();
    }

    private static String fmtVec(double x, double y, double z) {
        return String.format(Locale.ROOT, "(%.2f,%.2f,%.2f)", x, y, z);
    }

    private static String sanitize(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    private static double parseDouble(String key, double fallback) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static void log(String msg) {
        System.out.println("[MULTIBLOCK_AUDIT] " + msg);
    }

    /** MultiBufferSource that discards all draws and records exact min/max vertex bounds. */
    private static final class BoundsCaptureSource implements MultiBufferSource {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        int vertices;

        private final VertexConsumer consumer = new VertexConsumer() {
            private VertexConsumer record(double x, double y, double z) {
                if (Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    if (z < minZ) minZ = z;
                    if (z > maxZ) maxZ = z;
                    vertices++;
                }
                return this;
            }

            //? if < 1.21.1 {
            @Override public VertexConsumer vertex(double x, double y, double z) { return record(x, y, z); }
            @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
            @Override public VertexConsumer uv(float u, float v) { return this; }
            @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
            @Override public VertexConsumer uv2(int u, int v) { return this; }
            @Override public VertexConsumer normal(float x, float y, float z) { return this; }
            @Override public void endVertex() {}
            @Override public void defaultColor(int r, int g, int b, int a) {}
            @Override public void unsetDefaultColor() {}
            //?} else {
            /*@Override public VertexConsumer addVertex(float x, float y, float z) { return record(x, y, z); }
            @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
            @Override public VertexConsumer setUv(float u, float v) { return this; }
            @Override public VertexConsumer setUv1(int u, int v) { return this; }
            @Override public VertexConsumer setUv2(int u, int v) { return this; }
            @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
            *///?}
            //? if >=26.1 {
            /*@Override public VertexConsumer setUv3(float u, float v) { return this; }
            @Override public VertexConsumer setColor(int argb) { return this; }
            *///?}
        };

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            return consumer;
        }
    }
}

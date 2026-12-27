package com.hbm_m.worldimport.client;

import com.hbm_m.worldimport.engine.ImportProgress;
import com.hbm_m.worldimport.engine.WorldImportPipeline;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.nio.file.Path;
import java.util.Map;

/**
 * {@code OptimizeWorldScreen}-style progress screen running the pure NBT FILES phase off the
 * render thread while holding {@code LevelStorageAccess}, then closing all handles cleanly
 * before handing control back to vanilla {@code WorldOpenFlows}.
 */
public class WorldImportProgressScreen extends Screen {

    private final Screen parent;
    private final WorldOpenFlows flows;
    private final String levelName;
    private final Path worldDir;
    private final Runnable onFail;
    private final ImportProgress progress = new ImportProgress();
    private volatile boolean workerExited;
    private volatile boolean completedOk;
    private volatile boolean handedBack;

    public WorldImportProgressScreen(
            Screen parent,
            WorldOpenFlows flows,
            String levelName,
            Path worldDir,
            Runnable onFail
    ) {
        super(Component.translatable("gui.hbm_m.world_import.progress_title"));
        this.parent = parent;
        this.flows = flows;
        this.levelName = levelName;
        this.worldDir = worldDir;
        this.onFail = onFail;
    }

    @Override
    protected void init() {
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, btn -> {
            progress.requestCancel();
            btn.active = false;
        }).bounds(this.width / 2 - 100, this.height / 4 + 150, 200, 20).build());

        startWorker();
    }

    private void startWorker() {
        if (this.minecraft == null) return;
        LevelStorageSource source = this.minecraft.getLevelSource();
        String name = this.levelName;
        Path dir = this.worldDir;
        Thread worker = new Thread(() -> {
            boolean ok = false;
            try (LevelStorageSource.LevelStorageAccess ignored = source.createAccess(name)) {
                ok = WorldImportPipeline.runFilesPhase(dir, progress);
            } catch (Throwable t) {
                progress.error = t.getMessage() != null ? t.getMessage() : t.toString();
            } finally {
                completedOk = ok;
                workerExited = true;
            }
        }, "hbm_m-world-import");
        worker.setDaemon(true);
        worker.start();
    }

    @Override
    public void tick() {
        if (!workerExited || handedBack || this.minecraft == null) return;
        handedBack = true;

        if (completedOk) {
            WorldImportSession.allowOnce(levelName);
            //? if < 1.21.1 {
            flows.loadLevel(parent, levelName);
            //?} else {
            /*flows.openWorld(levelName, onFail != null ? onFail : () -> this.minecraft.setScreen(parent));
            *///?}
        } else {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        //? if < 1.21.1 {
        this.renderBackground(g);
        //?} else {
        /*this.renderBackground(g, mouseX, mouseY, partialTick);
        *///?}
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 24, 0xFFFFFF);

        Component phaseText = Component.translatable("gui.hbm_m.world_import.phase", progress.phase());
        g.drawCenteredString(this.font, phaseText, cx, 44, 0xCCCCCC);

        int barLeft = cx - 150;
        int barRight = cx + 150;
        int barTop = this.height / 4 + 60;
        int barBottom = barTop + 14;
        g.fill(barLeft - 1, barTop - 1, barRight + 1, barBottom + 1, 0xFF000000);
        g.fill(barLeft, barTop, barRight, barBottom, 0xFF333333);

        // Per-dimension colored segments matching OptimizeWorldScreen style.
        int totalRegions = Math.max(1, progress.regionsTotal.get());
        int cursor = barLeft;
        for (Map.Entry<String, ImportProgress.DimProgress> e : progress.dimensions().entrySet()) {
            int done = e.getValue().done.get();
            if (done <= 0) continue;
            int widthPx = Mth.floor((float) done / (float) totalRegions * (barRight - barLeft));
            if (widthPx > 0) {
                int color = colorForDimension(e.getKey());
                int end = Math.min(barRight, cursor + widthPx);
                g.fill(cursor, barTop, end, barBottom, color);
                cursor = end;
            }
        }

        int pct = Mth.clamp(Math.round(progress.overallFraction() * 100.0f), 0, 100);
        g.drawCenteredString(this.font, Component.literal(pct + "%"), cx, barTop + 3, 0xFFFFFF);

        Component stats = Component.translatable(
                "gui.hbm_m.world_import.stats",
                progress.regionsDone.get(),
                progress.regionsTotal.get(),
                progress.chunksConverted.get(),
                progress.machinesConverted.get(),
                progress.leftoversParked.get()
        );
        g.drawCenteredString(this.font, stats, cx, barBottom + 12, 0xAAAAAA);

        if (progress.error != null) {
            g.drawCenteredString(this.font, Component.literal(progress.error), cx, barBottom + 28, 0xFF5555);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private static int colorForDimension(String dimId) {
        return switch (dimId) {
            case "minecraft:overworld" -> 0xFF00CC44;
            case "minecraft:the_nether" -> 0xFFCC2222;
            case "minecraft:the_end" -> 0xFFEEEE33;
            default -> 0xFF33BBEE;
        };
    }
}

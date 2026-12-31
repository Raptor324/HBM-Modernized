package com.hbm_m.worldimport.client;

import com.hbm_m.worldimport.detect.ExternalPortDetector;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Warning dialog shown before opening a world containing external {@code hbm:*} format data.
 * Provides 3 buttons: Backup, Convert/Resume, Cancel (Cancel never writes a declined flag).
 */
public class WorldImportPromptScreen extends Screen {

    private final Screen parent;
    private final WorldOpenFlows flows;
    private final String levelName;
    private final Path worldDir;
    private final ExternalPortDetector.Result detection;
    private final Runnable onFail;

    private Button backupButton;
    private Button convertButton;
    private boolean backupInProgress;
    private boolean backupDone;
    private long backupBytes;
    private String backupError;

    public WorldImportPromptScreen(
            Screen parent,
            WorldOpenFlows flows,
            String levelName,
            Path worldDir,
            ExternalPortDetector.Result detection,
            Runnable onFail
    ) {
        super(Component.translatable("gui.hbm_m.world_import.title"));
        this.parent = parent;
        this.flows = flows;
        this.levelName = levelName;
        this.worldDir = worldDir;
        this.detection = detection;
        this.onFail = onFail;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int buttonY = this.height / 2 + 44;
        int btnWidth = Math.min(130, (this.width - 28) / 3);
        int gap = 8;

        this.backupButton = Button.builder(backupLabel(), btn -> startBackup())
                .bounds(centerX - btnWidth - gap - btnWidth / 2, buttonY, btnWidth, 20)
                .build();
        this.backupButton.active = !backupInProgress && !backupDone;

        boolean isResume = detection.status() == ExternalPortDetector.Status.RESUME_NEEDED;
        boolean mismatch = detection.status() == ExternalPortDetector.Status.VERSION_MISMATCH;
        Component convertLabel = Component.translatable(
                isResume ? "gui.hbm_m.world_import.button_resume" : "gui.hbm_m.world_import.button_convert"
        );
        this.convertButton = Button.builder(convertLabel, btn -> onConvertPressed())
                .bounds(centerX - btnWidth / 2, buttonY, btnWidth, 20)
                .build();
        this.convertButton.active = !mismatch && !backupInProgress;

        Button cancelButton = Button.builder(CommonComponents.GUI_CANCEL, btn -> onCancelPressed())
                .bounds(centerX + btnWidth / 2 + gap, buttonY, btnWidth, 20)
                .build();

        this.addRenderableWidget(this.backupButton);
        this.addRenderableWidget(this.convertButton);
        this.addRenderableWidget(cancelButton);
    }

    private Component backupLabel() {
        if (backupDone) {
            long mb = Math.max(1L, backupBytes / (1024L * 1024L));
            return Component.translatable("gui.hbm_m.world_import.button_backup_done", mb);
        }
        if (backupInProgress) {
            return Component.translatable("gui.hbm_m.world_import.button_backup_working");
        }
        return Component.translatable("gui.hbm_m.world_import.button_backup");
    }

    private void startBackup() {
        if (backupInProgress || backupDone || this.minecraft == null) return;
        backupInProgress = true;
        backupError = null;
        this.backupButton.active = false;
        this.backupButton.setMessage(backupLabel());
        this.convertButton.active = false;

        LevelStorageSource source = this.minecraft.getLevelSource();
        String name = this.levelName;
        Thread worker = new Thread(() -> {
            long size = 0L;
            String err = null;
            try (LevelStorageSource.LevelStorageAccess access = source.createAccess(name)) {
                size = access.makeWorldBackup();
            } catch (IOException | RuntimeException e) {
                err = e.getMessage() != null ? e.getMessage() : e.toString();
            }
            long finalSize = size;
            String finalErr = err;
            this.minecraft.execute(() -> {
                backupInProgress = false;
                if (finalErr == null) {
                    backupDone = true;
                    backupBytes = finalSize;
                } else {
                    backupError = finalErr;
                }
                if (this.backupButton != null) {
                    this.backupButton.setMessage(backupLabel());
                    this.backupButton.active = !backupDone;
                }
                if (this.convertButton != null) {
                    this.convertButton.active = detection.status() != ExternalPortDetector.Status.VERSION_MISMATCH;
                }
            });
        }, "hbm_m-world-backup");
        worker.setDaemon(true);
        worker.start();
    }

    private void onConvertPressed() {
        if (this.minecraft == null) return;
        if (detection.status() == ExternalPortDetector.Status.VERSION_MISMATCH) return;
        if (backupDone || detection.status() == ExternalPortDetector.Status.RESUME_NEEDED) {
            openProgress();
            return;
        }
        this.minecraft.setScreen(new ConfirmScreen(
                confirmed -> {
                    if (confirmed) {
                        openProgress();
                    } else {
                        this.minecraft.setScreen(this);
                    }
                },
                Component.translatable("gui.hbm_m.world_import.no_backup_title"),
                Component.translatable("gui.hbm_m.world_import.no_backup_desc"),
                Component.translatable("gui.hbm_m.world_import.button_convert"),
                CommonComponents.GUI_BACK
        ));
    }

    private void openProgress() {
        if (this.minecraft == null) return;
        this.minecraft.setScreen(new WorldImportProgressScreen(this.parent, this.flows, this.levelName, this.worldDir, this.onFail));
    }

    private void onCancelPressed() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
        if (this.onFail != null && this.parent == null) {
            this.onFail.run();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        //? if < 1.21.1 {
        this.renderBackground(g);
        //?}
        // Newer Screen.render draws the blurred background before its widgets.
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        int cy = this.height / 2;

        g.drawCenteredString(this.font, this.title, cx, cy - 68, 0xFFFF55);
        Component body = Component.translatable(
                detection.status() == ExternalPortDetector.Status.RESUME_NEEDED
                        ? "gui.hbm_m.world_import.desc_resume"
                        : "gui.hbm_m.world_import.desc",
                this.levelName
        );
        int wrap = Math.min(360, this.width - 24);
        g.drawWordWrap(this.font, body, cx - wrap / 2, cy - 46, wrap, 0xCCCCCC);

        if (detection.status() == ExternalPortDetector.Status.VERSION_MISMATCH) {
            Component warn = Component.translatable(
                    "gui.hbm_m.world_import.version_mismatch",
                    detection.worldMcBranch(),
                    detection.currentMcBranch()
            ).withStyle(ChatFormatting.GOLD);
            g.drawWordWrap(this.font, warn, cx - wrap / 2, cy + 14, wrap, 0xFFAA00);
        } else if (backupError != null) {
            Component err = Component.translatable("gui.hbm_m.world_import.backup_error", backupError)
                    .withStyle(ChatFormatting.RED);
            g.drawWordWrap(this.font, err, cx - wrap / 2, cy + 14, wrap, 0xFF5555);
        }
    }

    @Override
    public void onClose() {
        onCancelPressed();
    }
}

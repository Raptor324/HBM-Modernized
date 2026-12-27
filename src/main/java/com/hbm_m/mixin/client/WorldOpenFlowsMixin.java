package com.hbm_m.mixin.client;

import com.hbm_m.worldimport.client.WorldImportPromptScreen;
import com.hbm_m.worldimport.client.WorldImportSession;
import com.hbm_m.worldimport.detect.ExternalPortDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;

/**
 * Intercepts singleplayer world open BEFORE vanilla acquires {@code session.lock},
 * offering backup/conversion when strict external {@code hbm:*} format markers are found.
 */
@Mixin(WorldOpenFlows.class)
public abstract class WorldOpenFlowsMixin {

    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private LevelStorageSource levelSource;

    //? if < 1.21.1 {
    @Inject(method = "loadLevel", at = @At("HEAD"), cancellable = true)
    private void hbm_m$interceptWorldOpen(Screen lastScreen, String levelName, CallbackInfo ci) {
        if (WorldImportSession.consumeBypass(levelName)) return;
        Path worldDir = this.levelSource.getBaseDir().resolve(levelName);
        ExternalPortDetector.Result result = ExternalPortDetector.inspect(worldDir);
        if (!result.shouldPrompt()) return;
        ci.cancel();
        WorldOpenFlows self = (WorldOpenFlows) (Object) this;
        this.minecraft.setScreen(new WorldImportPromptScreen(lastScreen, self, levelName, worldDir, result, null));
    }
    //?} else {
    /*@Inject(method = "openWorld", at = @At("HEAD"), cancellable = true)
    private void hbm_m$interceptWorldOpen(String levelName, Runnable onFail, CallbackInfo ci) {
        if (WorldImportSession.consumeBypass(levelName)) return;
        Path worldDir = this.levelSource.getBaseDir().resolve(levelName);
        ExternalPortDetector.Result result = ExternalPortDetector.inspect(worldDir);
        if (!result.shouldPrompt()) return;
        ci.cancel();
        WorldOpenFlows self = (WorldOpenFlows) (Object) this;
        Screen parent = this.minecraft.screen;
        this.minecraft.setScreen(new WorldImportPromptScreen(parent, self, levelName, worldDir, result, onFail));
    }
    *///?}
}

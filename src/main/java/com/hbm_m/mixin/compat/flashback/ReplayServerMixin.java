package com.hbm_m.mixin.compat.flashback;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm_m.compat.flashback.FlashbackLegacyRemapper;
import com.hbm_m.compat.flashback.ReplayTimeline;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.playback.ReplayServer", remap = false)
public abstract class ReplayServerMixin implements ReplayTimeline.Source {

    @Shadow(remap = false) private int currentTick;

    @Unique
    private volatile ReplayTimeline hbm_m$effects = new ReplayTimeline();

    @Override
    public ReplayTimeline hbm_m$timeline() {
        return hbm_m$effects;
    }

    @Inject(method = "playSnapshot", at = @At("HEAD"), remap = false, require = 0)
    private void hbm_m$beginSnapshot(CallbackInfo ci) {
        hbm_m$effects = new ReplayTimeline();
    }

    @ModifyArg(method = "handleGamePacket", remap = false, require = 0, index = 0,
            at = @At(value = "INVOKE", target = "Lcom/moulberry/flashback/packet/FlashbackRawCustomPayload;<init>([BZ)V"))
    private byte[] hbm_m$recordParticleTime(byte[] bytes) {
        hbm_m$effects.recordPayload(bytes, currentTick);
        return bytes;
    }

    @Unique
    private static final Logger hbm_m$LOGGER = LogUtils.getLogger();

    @Unique
    private boolean hbm_m$legacyRemap = false;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void hbm_m$checkLegacyReplay(CallbackInfo ci) {
        try {
            Field fsField = this.getClass().getDeclaredField("playbackFileSystem");
            fsField.setAccessible(true);
            Object fsObj = fsField.get(this);
            if (fsObj instanceof FileSystem fs) {
                Path metaPath = fs.getPath("/metadata.json");
                if (Files.exists(metaPath)) {
                    String jsonStr = Files.readString(metaPath);
                    JsonObject root = JsonParser.parseString(jsonStr).getAsJsonObject();
                    // The bundled dump is a 1.21.1/NeoForge dump: never touch replays of another MC version.
                    JsonElement mcVersion = root.get("version_string");
                    if (mcVersion == null || !"1.21.1".equals(mcVersion.getAsString())) {
                        return;
                    }
                    JsonObject modVersions = root.getAsJsonObject("modVersions");
                    if (modVersions != null && modVersions.has("hbm_m")) {
                        JsonElement el = modVersions.get("hbm_m");
                        String ver = el != null && el.isJsonPrimitive() ? el.getAsString() : null;
                        if (FlashbackLegacyRemapper.isLegacyVersion(ver)) {
                            FlashbackLegacyRemapper.ensureInitialized();
                            this.hbm_m$legacyRemap = true;
                            hbm_m$LOGGER.info("[HBM-Flashback] Detected legacy replay (hbm_m={}), legacy ID remapping enabled", ver);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            hbm_m$LOGGER.warn("[HBM-Flashback] Could not inspect replay metadata.json", t);
        }
    }

    @Inject(method = "handleGamePacket", at = @At("HEAD"), remap = false, require = 0)
    private void hbm_m$enterGamePacket(CallbackInfo ci) {
        if (this.hbm_m$legacyRemap) {
            FlashbackLegacyRemapper.enter();
        }
    }

    @Inject(method = "handleGamePacket", at = @At("RETURN"), remap = false, require = 0)
    private void hbm_m$exitGamePacket(CallbackInfo ci) {
        if (this.hbm_m$legacyRemap) {
            FlashbackLegacyRemapper.exit();
        }
    }

    @Inject(method = "handleLevelChunkCached", at = @At("HEAD"), remap = false, require = 0)
    private void hbm_m$enterChunkCached(CallbackInfo ci) {
        if (this.hbm_m$legacyRemap) {
            FlashbackLegacyRemapper.enter();
        }
    }

    @Inject(method = "handleLevelChunkCached", at = @At("RETURN"), remap = false, require = 0)
    private void hbm_m$exitChunkCached(CallbackInfo ci) {
        if (this.hbm_m$legacyRemap) {
            FlashbackLegacyRemapper.exit();
        }
    }
}

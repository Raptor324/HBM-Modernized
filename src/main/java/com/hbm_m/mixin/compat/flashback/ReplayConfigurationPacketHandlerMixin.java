package com.hbm_m.mixin.compat.flashback;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.Map;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.playback.ReplayConfigurationPacketHandler", remap = false)
public abstract class ReplayConfigurationPacketHandlerMixin {

    @Unique
    private static final Logger hbm_m$LOGGER = LogUtils.getLogger();

    @Inject(method = "flushPendingConfiguration", at = @At("HEAD"), remap = false, require = 0)
    private void hbm_m$filterMissingTagRegistries(CallbackInfo ci) {
        try {
            Field pendingTagsField = this.getClass().getDeclaredField("pendingTags");
            pendingTagsField.setAccessible(true);
            Object tagsObj = pendingTagsField.get(this);
            if (!(tagsObj instanceof Map<?, ?> pendingTags) || pendingTags.isEmpty()) {
                return;
            }

            Field serverField = this.getClass().getDeclaredField("replayServer");
            serverField.setAccessible(true);
            Object serverObj = serverField.get(this);
            if (!(serverObj instanceof MinecraftServer server)) {
                return;
            }

            RegistryAccess access = server.registryAccess();
            Iterator<? extends Map.Entry<?, ?>> it = pendingTags.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<?, ?> entry = it.next();
                if (entry.getKey() instanceof ResourceKey<?> key) {
                    @SuppressWarnings("unchecked")
                    ResourceKey<? extends Registry<?>> regKey = (ResourceKey<? extends Registry<?>>) key;
                    if (access.registry(regKey).isEmpty()) {
                        hbm_m$LOGGER.warn("[HBM-Flashback] Skipping tags for missing registry {} in replay", regKey.location());
                        it.remove();
                    }
                }
            }
        } catch (Throwable t) {
            hbm_m$LOGGER.warn("[HBM-Flashback] Failed to filter pendingTags for missing registries", t);
        }
    }
}

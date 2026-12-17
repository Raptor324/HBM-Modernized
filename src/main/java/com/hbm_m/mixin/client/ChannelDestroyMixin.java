package com.hbm_m.mixin.client;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.client.sound.VehicleCabinSoundEngine;
import com.mojang.blaze3d.audio.Channel;

/**
 * Evicts destroyed OpenAL source IDs from {@link VehicleCabinSoundEngine} before OpenAL reuses them.
 */
@Mixin(Channel.class)
public abstract class ChannelDestroyMixin {

    @Shadow
    @Final
    private int source;

    @Inject(method = "destroy", at = @At("HEAD"))
    private void hbm_m$onChannelDestroy(CallbackInfo ci) {
        VehicleCabinSoundEngine.onChannelDestroy(this.source);
    }
}

package com.hbm_m.mixin.client;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.client.sound.VehicleCabinSoundEngine;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;

/**
 * Hooks into {@link SoundEngine} to apply BRDM-2 armored cabin low-pass filtering in 1st-person view.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {

    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    // Queue the filter before even a cached buffer can enqueue playback.
    @Inject(method = "play", require = 0,
            slice = @Slice(from = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.GETFIELD,
                    target = "Lnet/minecraft/client/sounds/SoundEngine;instanceToChannel:Ljava/util/Map;")),
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V"))
    private void hbm_m$onSoundPlay(SoundInstance sound, CallbackInfo ci) {
        VehicleCabinSoundEngine.onSoundPlayed(sound, this.instanceToChannel.get(sound));
    }

    @Inject(method = "tickNonPaused", at = @At("TAIL"))
    private void hbm_m$onSoundTick(CallbackInfo ci) {
        VehicleCabinSoundEngine.onSoundEngineTick(this.instanceToChannel);
    }

    @Inject(method = "destroy", at = @At("TAIL"))
    private void hbm_m$onSoundDestroy(CallbackInfo ci) {
        VehicleCabinSoundEngine.onSoundEngineDestroy();
    }

    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
            at = @At("RETURN"), cancellable = true)
    private void hbm_m$onCalculateVolume(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        float mult = VehicleCabinSoundEngine.getFallbackVolumeMultiplier(sound);
        if (mult < 0.999F) {
            cir.setReturnValue(cir.getReturnValueF() * mult);
        }
    }
}

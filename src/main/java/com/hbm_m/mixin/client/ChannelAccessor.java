package com.hbm_m.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the OpenAL source handle on {@link Channel} for cabin low-pass filtering.
 */
@Mixin(Channel.class)
public interface ChannelAccessor {

    @Accessor("source")
    int hbm_m$getSource();
}

package com.hbm_m.platform.legacy;

import java.util.function.Function;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * [26.x] Since 26.x, blocks no longer have {@code codec()}, and {@code BlockBehaviour.simpleCodec}
 * is gone. The old {@code CODEC} fields remain in the source (for 1.21.1); Stonecutter redirects
 * {@code simpleCodec(...)} here and removes {@code @Override} on {@code codec()}
 * (rules {@code mc26_simplecodec} / {@code mc26_codec_override}). The codec is never used.
 */
public final class BlockCodecs {

    private BlockCodecs() {}

    public static <B> MapCodec<B> legacySimpleCodec(Function<BlockBehaviour.Properties, B> factory) {
        return MapCodec.unit(() -> {
            throw new UnsupportedOperationException("Block codecs do not exist on Minecraft 26.x");
        });
    }
}

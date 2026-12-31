package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockHooks;

import net.minecraft.world.level.block.Block;

/** [26.x] Attaches {@link LegacyBlockHooks} to all blocks (counterpart to build-time interface injection). */
@Mixin(Block.class)
public abstract class BlockLegacyHooksMixin implements LegacyBlockHooks {
}

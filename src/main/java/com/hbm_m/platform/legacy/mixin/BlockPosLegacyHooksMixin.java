package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockPosHooks;

import net.minecraft.core.BlockPos;

/** [26.x] Attaches {@link LegacyBlockPosHooks} to {@code BlockPos} (counterpart to interface injection). */
@Mixin(BlockPos.class)
public abstract class BlockPosLegacyHooksMixin implements LegacyBlockPosHooks {
}

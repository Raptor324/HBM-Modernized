package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockPosHooks;

import net.minecraft.core.BlockPos;

/** [26.x] Hängt {@link LegacyBlockPosHooks} an {@code BlockPos} (Gegenstück zur Interface-Injection). */
@Mixin(BlockPos.class)
public abstract class BlockPosLegacyHooksMixin implements LegacyBlockPosHooks {
}

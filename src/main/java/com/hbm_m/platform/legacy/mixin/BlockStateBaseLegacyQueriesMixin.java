package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockStateQueries;

import net.minecraft.world.level.block.state.BlockBehaviour;

/** [26.x] Attaches {@link LegacyBlockStateQueries} to all BlockStates (counterpart to build-time interface injection). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseLegacyQueriesMixin implements LegacyBlockStateQueries {
}

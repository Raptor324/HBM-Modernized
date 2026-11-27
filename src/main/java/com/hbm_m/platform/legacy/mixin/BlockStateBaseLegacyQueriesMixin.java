package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockStateQueries;

import net.minecraft.world.level.block.state.BlockBehaviour;

/** [26.x] Hängt {@link LegacyBlockStateQueries} an alle BlockStates (Gegenstück zur Interface-Injection im Build). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseLegacyQueriesMixin implements LegacyBlockStateQueries {
}

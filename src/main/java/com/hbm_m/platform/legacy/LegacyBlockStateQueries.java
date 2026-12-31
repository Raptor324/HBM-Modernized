package com.hbm_m.platform.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * [26.x] Old {@code BlockState} queries with Level/Pos parameters, which Mojang made parameterless in 1.21.2+.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on
 * {@code BlockBehaviour.BlockStateBase}; at runtime, it is attached by
 * {@link com.hbm_m.platform.legacy.mixin.BlockStateBaseLegacyQueriesMixin}. This lets existing
 * {@code state.isSolidRender(level, pos)} calls compile unchanged.
 */
public interface LegacyBlockStateQueries {

	default boolean isSolidRender(BlockGetter level, BlockPos pos) {
		return ((BlockBehaviour.BlockStateBase) (Object) this).isSolidRender();
	}

	/** {@code blocksMotion()} from 1.21.1 (same definition). */
	default boolean blocksMotion() {
		BlockBehaviour.BlockStateBase self = (BlockBehaviour.BlockStateBase) (Object) this;
		net.minecraft.world.level.block.Block block = self.getBlock();
		return block != net.minecraft.world.level.block.Blocks.COBWEB
				&& block != net.minecraft.world.level.block.Blocks.BAMBOO_SAPLING
				&& self.isSolid();
	}
}

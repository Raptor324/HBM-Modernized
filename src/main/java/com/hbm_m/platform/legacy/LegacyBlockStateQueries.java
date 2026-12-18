package com.hbm_m.platform.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * [26.x] Alte {@code BlockState}-Abfragen mit Level/Pos-Parametern, die Mojang ab 1.21.2 parameterlos gemacht hat.
 *
 * <p>Per Interface-Injection ({@code aw/26.3.interfaces.json}) sieht der Compiler dieses Interface auf
 * {@code BlockBehaviour.BlockStateBase}; zur Laufzeit hängt es
 * {@link com.hbm_m.platform.legacy.mixin.BlockStateBaseLegacyQueriesMixin} an. So kompilieren die bestehenden
 * {@code state.isSolidRender(level, pos)}-Aufrufe unverändert.
 */
public interface LegacyBlockStateQueries {

	default boolean isSolidRender(BlockGetter level, BlockPos pos) {
		return ((BlockBehaviour.BlockStateBase) (Object) this).isSolidRender();
	}

	/** {@code blocksMotion()} aus 1.21.1 (gleiche Definition). */
	default boolean blocksMotion() {
		BlockBehaviour.BlockStateBase self = (BlockBehaviour.BlockStateBase) (Object) this;
		net.minecraft.world.level.block.Block block = self.getBlock();
		return block != net.minecraft.world.level.block.Blocks.COBWEB
				&& block != net.minecraft.world.level.block.Blocks.BAMBOO_SAPLING
				&& self.isSolid();
	}
}

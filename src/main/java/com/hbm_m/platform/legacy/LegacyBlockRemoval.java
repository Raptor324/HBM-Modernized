package com.hbm_m.platform.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * [26.x] Replacement for {@code BlockBehaviour#onRemove(BlockState, Level, BlockPos, BlockState, boolean)},
 * which Mojang replaced in 1.21.2 with {@code affectNeighborsAfterRemoval} / {@code BlockEntity#preRemoveSideEffects}.
 *
 * <p>Via interface injection ({@code aw/26.3.interfaces.json}), the compiler sees this interface on
 * {@code BlockBehaviour}; at runtime, {@link com.hbm_m.platform.legacy.mixin.BlockBehaviourLegacyRemovalMixin}
 * attaches it. This lets the ~140 existing {@code @Override onRemove(...)} methods including {@code super.onRemove(...)}
 * compile unchanged. It is called from {@link com.hbm_m.platform.legacy.mixin.LevelChunkLegacyRemovalMixin},
 * at the same place as in 1.21.1 (server-side only, after setting in the section, before the BE is removed).
 *
 * <p>The default part of 1.21.1 (removing the BE) is handled by vanilla itself in 26.x, so the default is empty.
 */
public interface LegacyBlockRemoval {

    default void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
    }
}

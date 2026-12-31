package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockRemoval;

import net.minecraft.world.level.block.state.BlockBehaviour;

/** [26.x] Attaches {@link LegacyBlockRemoval} to all blocks (counterpart to build-time interface injection). */
@Mixin(BlockBehaviour.class)
public abstract class BlockBehaviourLegacyRemovalMixin implements LegacyBlockRemoval {
}

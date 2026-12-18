package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm_m.platform.legacy.LegacyBlockHooks;

import net.minecraft.world.level.block.Block;

/** [26.x] Hängt {@link LegacyBlockHooks} an alle Blöcke (Gegenstück zur Interface-Injection im Build). */
@Mixin(Block.class)
public abstract class BlockLegacyHooksMixin implements LegacyBlockHooks {
}

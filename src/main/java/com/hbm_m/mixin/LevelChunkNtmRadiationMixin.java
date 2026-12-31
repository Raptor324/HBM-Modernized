// SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
// SPDX-License-Identifier: LGPL-3.0-only
//
// Port from NTM Next (com.hbm.mixin.MixinLevelChunk#hbm$radShieldEdit), commit 3f9a261a.

package com.hbm_m.mixin;

import com.hbm_m.radiation.ntmnext.NtmRadiationSystem;
import com.hbm_m.radiation.ntmnext.RadiationSystemSelector;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports block changes to the NTM-Next radiation field (only when radiationSystem = ADVANCED):
 * shielding/source change -> rebuild section, diffusivity change -> re-average.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkNtmRadiationMixin {

    @Inject(method = "setBlockState", at = @At("HEAD"))
    //? if >= 1.21.5 {
    /*private void hbm_m$ntmRadShieldEdit(BlockPos pos, BlockState state, int flags,
                                         CallbackInfoReturnable<BlockState> cir) {
    *///?} else {
    private void hbm_m$ntmRadShieldEdit(BlockPos pos, BlockState state, boolean isMoving,
                                         CallbackInfoReturnable<BlockState> cir) {
    //?}
        if (!RadiationSystemSelector.isAdvanced()) return;
        NtmRadiationSystem.onBlockStateReplaced((LevelChunk) (Object) this, pos, state);
    }
}

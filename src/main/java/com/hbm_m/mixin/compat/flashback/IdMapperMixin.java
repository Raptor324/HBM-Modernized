package com.hbm_m.mixin.compat.flashback;

import com.hbm_m.compat.flashback.FlashbackLegacyRemapper;
import net.minecraft.core.IdMapper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applied only when Flashback is loaded (see HbmMixinConfigPlugin). */
@Mixin(IdMapper.class)
public abstract class IdMapperMixin<T> {

    @SuppressWarnings("unchecked")
    @Inject(method = "byId", at = @At("HEAD"), cancellable = true, require = 0)
    private void hbm_m$remapLegacyBlockState(int id, CallbackInfoReturnable<T> cir) {
        if (!FlashbackLegacyRemapper.isActive()) {
            return;
        }
        if ((Object) this == Block.BLOCK_STATE_REGISTRY) {
            BlockState remapped = FlashbackLegacyRemapper.remapBlockState(id);
            if (remapped != null) {
                cir.setReturnValue((T) remapped);
            }
        }
    }
}

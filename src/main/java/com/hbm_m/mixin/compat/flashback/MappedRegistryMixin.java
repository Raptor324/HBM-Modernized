package com.hbm_m.mixin.compat.flashback;

import com.hbm_m.compat.flashback.FlashbackLegacyRemapper;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Applied only when Flashback is loaded (see HbmMixinConfigPlugin). */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryMixin<T> {

    @SuppressWarnings("unchecked")
    @Inject(method = "byId", at = @At("HEAD"), cancellable = true, require = 0)
    private void hbm_m$remapLegacyRegistryEntry(int id, CallbackInfoReturnable<T> cir) {
        if (!FlashbackLegacyRemapper.isActive()) {
            return;
        }
        Object remapped = FlashbackLegacyRemapper.remapRegistryEntry((Registry<?>) (Object) this, id);
        if (remapped != null) {
            cir.setReturnValue((T) remapped);
        }
    }

    //? if <26.1 {
    @SuppressWarnings("unchecked")
    @Inject(method = "getHolder(I)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true, require = 0)
    private void hbm_m$remapLegacyRegistryHolder(int id, CallbackInfoReturnable<Optional<Holder.Reference<T>>> cir) {
        if (!FlashbackLegacyRemapper.isActive()) {
            return;
        }
        MappedRegistry<T> self = (MappedRegistry<T>) (Object) this;
        Object remapped = FlashbackLegacyRemapper.remapRegistryEntry(self, id);
        if (remapped != null) {
            Optional<Holder.Reference<T>> holder = self.getResourceKey((T) remapped).flatMap(self::getHolder);
            if (holder.isPresent()) {
                cir.setReturnValue(holder);
            }
        }
    }
    //?}
}

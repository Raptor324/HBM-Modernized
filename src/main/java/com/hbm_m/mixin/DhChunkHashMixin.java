package com.hbm_m.mixin;

//? if neoforge && <26.1 {
/*import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.pos.DhChunkPos", remap = false)
public abstract class DhChunkHashMixin {
    @Shadow protected int x;
    @Shadow protected int z;

    // Arrays.hashCode(Object[]) starts at 1. Recompute for DhChunkPosMutable too.
    @WrapMethod(method = "hashCode()I", require = 1)
    private int hbm$hash(Operation<Integer> original) {
        return (31 + x) * 31 + z;
    }
}
*///?}

package com.hbm_m.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.IOWorker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(IOWorker.class)
public abstract class IOWorkerMixin {
    //? if forge {
    // Backport 1.21 PendingStore.copyData(). ChunkStorage adds/removes __context
    // on a loaded tag, which can race the writer if loadAsync returns its input.
    // Only the first Optional wraps pending data. Disk reads already own their tag.
    @ModifyArg(method = {"lambda$loadAsync$4", "m_223494_"}, remap = false,
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Ljava/util/Optional;ofNullable(Ljava/lang/Object;)Ljava/util/Optional;"),
            index = 0, require = 1)
    private Object hbm$copyPendingRead(Object data) {
        return data instanceof CompoundTag tag ? tag.copy() : data;
    }
    //?}
}

package com.hbm_m.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    //? if <26.1 {
    @org.spongepowered.asm.mixin.gen.Accessor("pendingUnloads")
    it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ChunkHolder> hbm$pendingUnloads();
    //?}

    @Invoker("getChunks")
    Iterable<ChunkHolder> invokeGetChunks();
}

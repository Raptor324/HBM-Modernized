package com.hbm_m.mixin;

//? if neoforge && <26.1 {
/*import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.chunk.BulkSectionAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

// BulkSectionAccess is per vein. Preserve locking, automatic growth and close.
@Mixin(BulkSectionAccess.class)
public abstract class OreSectionMixin {
    @Redirect(method = "<init>", at = @At(value = "NEW",
            target = "it/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap"), require = 1)
    private Long2ObjectOpenHashMap<LevelChunkSection> hbm$smallSectionMap() {
        return new Long2ObjectOpenHashMap<>(2);
    }
}
*///?}

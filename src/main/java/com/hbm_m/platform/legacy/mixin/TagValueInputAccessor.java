package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.TagValueInput;

/** [26.x] Zugriff auf den Roh-Tag hinter {@link TagValueInput} (für {@link EntityLegacySaveDataMixin}). */
@Mixin(TagValueInput.class)
public interface TagValueInputAccessor {

	@Accessor("input")
	CompoundTag hbm_m$input();
}

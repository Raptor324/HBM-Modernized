package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.platform.legacy.LegacyEntityHooks;
import com.hbm_m.platform.legacy.LegacyEntitySaveData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * [26.x] Ruft die alten {@code read/addAdditionalSaveData(CompoundTag)}-Overrides der Mod-Entities aus dem neuen
 * {@code ValueInput}/{@code ValueOutput}-Pfad auf (siehe {@link LegacyEntitySaveData}).
 */
@Mixin(Entity.class)
public abstract class EntityLegacySaveDataMixin implements LegacyEntitySaveData, LegacyEntityHooks {

	private static final String HBM_M_FALLBACK_KEY = "hbm_m_legacy";

	@Inject(method = "load", at = @At("TAIL"))
	private void hbm_m$legacyLoad(ValueInput input, CallbackInfo ci) {
		CompoundTag tag;
		if (input instanceof TagValueInput tagInput) {
			tag = ((TagValueInputAccessor) tagInput).hbm_m$input();
		} else {
			tag = input.read(HBM_M_FALLBACK_KEY, CompoundTag.CODEC).orElseGet(CompoundTag::new);
		}
		this.readAdditionalSaveData(tag);
	}

	@Inject(method = "saveWithoutId", at = @At("TAIL"))
	private void hbm_m$legacySave(ValueOutput output, CallbackInfo ci) {
		CompoundTag tag = new CompoundTag();
		this.addAdditionalSaveData(tag);
		if (tag.isEmpty()) {
			return;
		}
		if (output instanceof TagValueOutput tagOutput) {
			tagOutput.store(tag);
		} else {
			output.store(HBM_M_FALLBACK_KEY, CompoundTag.CODEC, tag);
		}
	}
}

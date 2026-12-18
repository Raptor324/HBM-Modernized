package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.platform.legacy.LegacyBlockEntitySaveData;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** [26.x] Ruft die alten {@code save/loadAdditional(CompoundTag, Provider)}-Overrides auf (siehe {@link LegacyBlockEntitySaveData}). */
@Mixin(BlockEntity.class)
public abstract class BlockEntityLegacySaveDataMixin implements LegacyBlockEntitySaveData {

	private static final String HBM_M_FALLBACK_KEY = "hbm_m_legacy";

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void hbm_m$legacyLoad(ValueInput input, CallbackInfo ci) {
		CompoundTag tag;
		if (input instanceof TagValueInput tagInput) {
			tag = ((TagValueInputAccessor) tagInput).hbm_m$input();
		} else {
			tag = input.read(HBM_M_FALLBACK_KEY, CompoundTag.CODEC).orElseGet(CompoundTag::new);
		}
		this.loadAdditional(tag, input.lookup());
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void hbm_m$legacySave(ValueOutput output, CallbackInfo ci) {
		CompoundTag tag = new CompoundTag();
		this.saveAdditional(tag, hbm_m$registries());
		if (tag.isEmpty()) {
			return;
		}
		if (output instanceof TagValueOutput tagOutput) {
			tagOutput.store(tag);
		} else {
			output.store(HBM_M_FALLBACK_KEY, CompoundTag.CODEC, tag);
		}
	}

	private HolderLookup.Provider hbm_m$registries() {
		BlockEntity self = (BlockEntity) (Object) this;
		if (self.getLevel() != null) {
			return self.getLevel().registryAccess();
		}
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		return server != null ? server.registryAccess() : RegistryAccess.EMPTY;
	}
}

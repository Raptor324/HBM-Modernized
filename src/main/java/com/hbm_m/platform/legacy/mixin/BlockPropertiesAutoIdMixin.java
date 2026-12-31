package com.hbm_m.platform.legacy.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.RegistrationContext;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * [26.x] Sets the block ID from {@link RegistrationContext} before the block constructor reads it
 * (effectiveDrops / effectiveDescriptionId otherwise throw "Block id not set").
 */
@Mixin(BlockBehaviour.Properties.class)
public abstract class BlockPropertiesAutoIdMixin {

	@Shadow private ResourceKey<Block> id;

	@Inject(method = {"effectiveDrops", "effectiveDescriptionId"}, at = @At("HEAD"))
	private void hbm_m$assignRegistrationId(CallbackInfoReturnable<?> cir) {
		ResourceKey<Block> key = RegistrationContext.current(Registries.BLOCK);
		if (key != null && RegistrationContext.shouldAssign(this, this.id, key)) {
			this.id = key;
			RegistrationContext.markAutoAssigned(this);
		}
	}
}

package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.NoCulling;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

/** [26.x] Entities mit dem alten {@code noCulling = true} werden nicht per Frustum weggecullt. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererNoCullingMixin {

	@Inject(method = "affectedByCulling", at = @At("HEAD"), cancellable = true)
	private void hbm_m$noCulling(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (NoCulling.isSet(entity)) {
			cir.setReturnValue(false);
		}
	}
}

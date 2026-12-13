package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.platform.legacy.client.HbmThermalHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** [26.x] Wärmebild: warme Entities zeichnen sich in den Umriss-Puffer, der dem Shader als Maske dient. */
@Mixin(Minecraft.class)
public abstract class MinecraftThermalGlowMixin {

	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void hbm_m$thermalGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (HbmThermalHandler.isThermalShaderModeActive() && HbmThermalHandler.isHotEntity(entity)) {
			cir.setReturnValue(true);
		}
	}
}

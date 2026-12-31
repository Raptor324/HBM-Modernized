package com.hbm_m.platform.legacy.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm_m.powerarmor.overlay.HbmThermalHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** [26.x] Thermal vision: warm entities render into the outline buffer, which serves as a mask for the shader. */
@Mixin(Minecraft.class)
public abstract class MinecraftThermalGlowMixin {

	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void hbm_m$thermalGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (HbmThermalHandler.isThermalShaderModeActive() && HbmThermalHandler.isHotEntity(entity)) {
			cir.setReturnValue(true);
		}
	}
}
